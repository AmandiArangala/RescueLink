package com.rescuelink.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.rescuelink.concurrency.ConfirmationTimer;
import com.rescuelink.dto.AmbulanceDtos;
import com.rescuelink.dto.OperatorDtos;
import com.rescuelink.entity.Ambulance;
import com.rescuelink.entity.Assignment;
import com.rescuelink.repository.AmbulanceRepository;
import com.rescuelink.repository.AssignmentRepository;
import com.rescuelink.tcpserver.TcpControlServer;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.UUID;

@Service
public class OperatorService {
    private final AmbulanceRepository ambulances;
    private final AssignmentRepository assignments;
    private final TcpControlServer tcpServer;
    private final SseEventHub events;
    private final AssignmentService assignmentService;
    private final TransactionTemplate transactions;
    private final ConfirmationTimer confirmations;
    private final StatusHistoryService statusHistory;
    private final ObjectMapper mapper = new ObjectMapper();

    public OperatorService(AmbulanceRepository ambulances, AssignmentRepository assignments,
                           TcpControlServer tcpServer, SseEventHub events,
                           AssignmentService assignmentService,
                           PlatformTransactionManager transactionManager,
                           ConfirmationTimer confirmations,
                           StatusHistoryService statusHistory) {
        this.ambulances = ambulances;
        this.assignments = assignments;
        this.tcpServer = tcpServer;
        this.events = events;
        this.assignmentService = assignmentService;
        this.transactions = new TransactionTemplate(transactionManager);
        this.confirmations = confirmations;
        this.statusHistory = statusHistory;
    }

    @Transactional(readOnly = true)
    public OperatorDtos.CurrentResponse current(String ambulanceId) {
        requireOperatorAmbulance(ambulanceId);
        Ambulance ambulance = ambulances.findById(ambulanceId).orElseThrow(() ->
                notFound("Ambulance not found"));
        Assignment assignment = assignments.findFirstByAmbulanceIdAndStatusOrderByAssignedAtDesc(
                ambulanceId, Assignment.AssignmentStatus.AWAITING_RESPONSE).orElse(null);
        if (assignment == null) {
            assignment = assignments.findFirstByAmbulanceIdAndStatusOrderByAssignedAtDesc(
                    ambulanceId, Assignment.AssignmentStatus.ACCEPTED).orElse(null);
        }
        return new OperatorDtos.CurrentResponse(
                OperatorDtos.AmbulanceResponse.from(ambulance),
                assignment == null ? null : OperatorDtos.AssignmentResponse.from(assignment),
                assignment == null ? null : OperatorDtos.ReportResponse.from(assignment.getReport()));
    }

    @Transactional
    public OperatorDtos.ActionResponse decision(String ambulanceId, OperatorDtos.DecisionRequest request) {
        Ambulance ambulance = requireOperatorAmbulance(ambulanceId);
        if (request.assignmentId() == null
                || request.decision() == null
                || (!request.decision().equals("ACCEPT") && !request.decision().equals("DECLINE"))) {
            throw new OperatorExceptions.ApiException(HttpStatus.BAD_REQUEST,
                    "VALIDATION_FAILED", "Assignment ID and ACCEPT or DECLINE are required");
        }
        Assignment assignment = assignments.findById(request.assignmentId()).orElseThrow(() ->
                notFound("Assignment not found"));
        if (!ambulanceId.equals(assignment.getAmbulance().getId())) {
            throw new OperatorExceptions.ApiException(HttpStatus.FORBIDDEN,
                    "FORBIDDEN_ROLE", "Assignment belongs to another ambulance");
        }
        if (assignment.getStatus() != Assignment.AssignmentStatus.AWAITING_RESPONSE
                || ambulance.getStatus() != Ambulance.AmbulanceStatus.ASSIGNED) {
            throw new OperatorExceptions.ApiException(HttpStatus.CONFLICT,
                    "INVALID_STATE", "Assignment is no longer awaiting a response");
        }
        if (assignment.getResponseDeadline() != null
                && assignment.getResponseDeadline().isBefore(Instant.now())) {
            throw new OperatorExceptions.ApiException(HttpStatus.CONFLICT,
                    "RESPONSE_DEADLINE_PASSED", "The response window for this assignment has closed");
        }
        if (!tcpServer.isConnected(ambulanceId)) {
            throw new OperatorExceptions.ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "SIMULATOR_NOT_CONNECTED", "The ambulance simulator is not connected");
        }

        String actionId = UUID.randomUUID().toString();
        ObjectNode command = mapper.createObjectNode();
        command.put("type", "APPLY_DECISION");
        command.put("actionId", actionId);
        command.put("assignmentId", assignment.getId());
        command.put("ambulanceId", ambulanceId);
        command.put("decision", request.decision());
        if (assignment.getResponseDeadline() != null) {
            command.put("deadlineEpochMs", assignment.getResponseDeadline().toEpochMilli());
        }
        scheduleConfirmation(actionId, ambulanceId, "APPLY_DECISION");

        if (!tcpServer.send(ambulanceId, command)) {
            confirmations.cancel(actionId);
            throw new OperatorExceptions.ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "SIMULATOR_NOT_CONNECTED", "The ambulance simulator could not receive the command");
        }
        return new OperatorDtos.ActionResponse(actionId, "WAITING_FOR_SIMULATOR");
    }

    @Transactional
    public OperatorDtos.ActionResponse status(String ambulanceId, OperatorDtos.StatusRequest request) {
        Ambulance ambulance = requireOperatorAmbulance(ambulanceId);
        if (request.action() == null) {
            throw validation("Status action is required");
        }
        boolean valid = switch (request.action()) {
            case "MISSION_COMPLETED" -> ambulance.getStatus() == Ambulance.AmbulanceStatus.ON_EMERGENCY;
            case "AT_HOSPITAL" -> ambulance.getStatus() == Ambulance.AmbulanceStatus.RETURNING
                    || ambulance.getStatus() == Ambulance.AmbulanceStatus.OUT_OF_SERVICE;
            case "OUT_OF_SERVICE" -> ambulance.getStatus() == Ambulance.AmbulanceStatus.AT_HOSPITAL;
            default -> false;
        };
        if (!valid) {
            throw new OperatorExceptions.ApiException(HttpStatus.CONFLICT,
                    "INVALID_STATE", "Status action is not valid from " + ambulance.getStatus());
        }
        if (!tcpServer.isConnected(ambulanceId)) {
            throw unavailable();
        }

        String actionId = UUID.randomUUID().toString();
        ObjectNode command = mapper.createObjectNode();
        command.put("type", "APPLY_STATUS");
        command.put("actionId", actionId);
        command.put("ambulanceId", ambulanceId);
        command.put("action", request.action());

        Assignment assignment = assignments.findFirstByAmbulanceIdAndStatusOrderByAssignedAtDesc(
                ambulanceId, Assignment.AssignmentStatus.ACCEPTED).orElse(null);
        if (assignment != null) command.put("assignmentId", assignment.getId());

        scheduleConfirmation(actionId, ambulanceId, "APPLY_STATUS");
        if (!tcpServer.send(ambulanceId, command)) {
            confirmations.cancel(actionId);
            throw unavailable();
        }
        return new OperatorDtos.ActionResponse(actionId, "WAITING_FOR_SIMULATOR");
    }

    /**
     * Wait for the simulator's reply on Member 5's {@link ConfirmationTimer}:
     * the reply is applied on a worker thread; with no reply within 5 s the
     * database is left unchanged and the operator is alerted.
     */
    private void scheduleConfirmation(String actionId, String ambulanceId, String commandType) {
        confirmations.expect(actionId,
                message -> {
                    try {
                        // Called on this object directly, so @Transactional would be
                        // bypassed; run it in an explicit transaction instead.
                        transactions.executeWithoutResult(status ->
                                applyConfirmedAction(actionId, ambulanceId, commandType, message));
                    } catch (RuntimeException exception) {
                        events.publish("OPERATOR", ambulanceId, "alert",
                                java.util.Map.of("error", "OPERATOR_ACTION_FAILED",
                                        "message", "The confirmed action could not be saved: "
                                                + String.valueOf(exception.getMessage()),
                                        "actionId", actionId));
                    }
                },
                () -> events.publish("OPERATOR", ambulanceId, "alert",
                        java.util.Map.of("error", "SIMULATOR_CONFIRMATION_TIMEOUT",
                                "message", "The simulator did not confirm within "
                                        + confirmations.timeoutSeconds() + " seconds",
                                "actionId", actionId)));
    }

    @Transactional
    public void applyConfirmedAction(String actionId, String ambulanceId,
                                     String commandType, JsonNode message) {
        String type = message.has("type") ? message.get("type").asText() : null;
        if ("REJECT".equals(type)) {
            events.publish("OPERATOR", ambulanceId, "alert",
                    java.util.Map.of("error", "SIMULATOR_REJECTED",
                            "message", "The simulator rejected the command: "
                                    + message.path("reason").asText("unknown reason"),
                            "actionId", actionId));
            return;
        }
        if (!"CONFIRM".equals(type)) return;

        if ("APPLY_DECISION".equals(commandType)) {
            // Delegate to the assignment service: its conditional claim makes
            // accept, decline and the timeout job safe against each other.
            long assignmentId = message.path("assignmentId").asLong();
            Assignment assignment = assignments.findById(assignmentId).orElseThrow(() ->
                    notFound("Assignment not found"));
            if ("ACCEPT".equals(message.path("decision").asText())) {
                assignmentService.accept(assignmentId);
            } else {
                // A decline confirmed after the window closed counts as a timeout.
                Instant deadline = assignment.getResponseDeadline();
                boolean late = deadline != null && Instant.now().isAfter(deadline);
                assignmentService.release(assignmentId, late
                        ? Assignment.AssignmentStatus.TIMED_OUT
                        : Assignment.AssignmentStatus.DECLINED);
            }
        } else {
            Ambulance ambulance = ambulances.findById(ambulanceId).orElseThrow(() ->
                    notFound("Ambulance not found"));
            Ambulance.AmbulanceStatus previous = ambulance.getStatus();
            Assignment completed = null;
            String action = message.path("action").asText();
            switch (action) {
                case "MISSION_COMPLETED" -> {
                    ambulance.setStatus(Ambulance.AmbulanceStatus.RETURNING);
                    completed = assignments.findFirstByAmbulanceIdAndStatusOrderByAssignedAtDesc(
                            ambulanceId, Assignment.AssignmentStatus.ACCEPTED).orElse(null);
                    if (completed != null) {
                        completed.setStatus(Assignment.AssignmentStatus.COMPLETED);
                        assignments.save(completed);
                    }
                }
                case "AT_HOSPITAL" -> ambulance.setStatus(Ambulance.AmbulanceStatus.AT_HOSPITAL);
                case "OUT_OF_SERVICE" -> ambulance.setStatus(Ambulance.AmbulanceStatus.OUT_OF_SERVICE);
                default -> { }
            }
            ambulances.save(ambulance);
            // Crew-driven changes belong in the fleet's status history too
            // (dispatch, accept and release are already recorded by AssignmentServiceImpl).
            if (previous != ambulance.getStatus()) {
                statusHistory.recordTransition(ambulance, completed, previous, ambulance.getStatus());
            }
        }
        // Reload: the assignment service's conditional updates clear the
        // persistence context, so publish the ambulance as stored now.
        Ambulance ambulance = ambulances.findById(ambulanceId).orElseThrow(() ->
                notFound("Ambulance not found"));
        events.publish("OPERATOR", ambulanceId, "ambulance.updated",
                OperatorDtos.AmbulanceResponse.from(ambulance));
        // Dispatchers track the fleet too (e.g. RETURNING after mission completed).
        events.toDispatchers("ambulance.updated", AmbulanceDtos.AmbulanceResponse.from(ambulance));
        events.publish("OPERATOR", ambulanceId, "assignment.updated",
                java.util.Map.of("actionId", actionId, "ambulanceId", ambulanceId));
    }

    private Ambulance requireOperatorAmbulance(String ambulanceId) {
        if (ambulanceId == null || !ambulanceId.matches("AMB-0[1-3]")) {
            throw new OperatorExceptions.ApiException(HttpStatus.FORBIDDEN,
                    "FORBIDDEN_ROLE", "A valid ambulance operator header is required");
        }
        return ambulances.findById(ambulanceId).orElseThrow(() ->
                notFound("Ambulance not found"));
    }

    private OperatorExceptions.ApiException unavailable() {
        return new OperatorExceptions.ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                "SIMULATOR_NOT_CONNECTED", "The ambulance simulator is not connected");
    }

    private OperatorExceptions.ApiException validation(String message) {
        return new OperatorExceptions.ApiException(HttpStatus.BAD_REQUEST,
                "VALIDATION_FAILED", message);
    }

    private OperatorExceptions.ApiException notFound(String message) {
        return new OperatorExceptions.ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", message);
    }
}
