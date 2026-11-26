package com.rescuelink.service;

import com.rescuelink.dto.AssignmentDtos.AssignmentResponse;
import com.rescuelink.dto.AssignmentDtos.CreateAssignmentRequest;
import com.rescuelink.entity.Ambulance;
import com.rescuelink.entity.Ambulance.AmbulanceStatus;
import com.rescuelink.entity.Assignment;
import com.rescuelink.entity.Assignment.AssignmentStatus;
import com.rescuelink.entity.EmergencyReport;
import com.rescuelink.entity.ReportStatus;
import com.rescuelink.exception.ResourceNotFoundException;
import com.rescuelink.repository.AmbulanceRepository;
import com.rescuelink.repository.AssignmentRepository;
import com.rescuelink.repository.AssignmentReservationRepository;
import com.rescuelink.repository.EmergencyReportRepository;
import com.rescuelink.service.AssignmentExceptions.ConflictException;
import com.rescuelink.event.AssignmentReservedEvent;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Member 2 - reservation + secure delivery logic for assignments.
 *
 * <p>The reservation (conditional ambulance update, report transition and
 * assignment row) happens in one transaction so two dispatchers cannot both
 * grab the same ambulance. TLS delivery to the simulator starts only
 * <em>after</em> the commit, exactly as api-contract section 3 requires: an
 * {@link AssignmentReservedEvent} hands it to Member 5's concurrent delivery
 * jobs and response timer ({@code com.rescuelink.concurrency}).</p>
 */
@Service
public class AssignmentServiceImpl implements AssignmentService {

    /** Assignments still awaiting or holding an active response. */
    private static final Set<AssignmentStatus> ACTIVE_STATUSES =
            EnumSet.of(AssignmentStatus.AWAITING_RESPONSE, AssignmentStatus.ACCEPTED);

    private final AssignmentRepository assignmentRepository;
    private final AssignmentReservationRepository reservationRepository;
    private final AmbulanceRepository ambulanceRepository;
    private final EmergencyReportRepository reportRepository;
    private final ApplicationEventPublisher applicationEvents;
    private final DispatchEventPublisher events;
    private final StatusHistoryService statusHistory;
    private final int responseTimeoutSeconds;

    public AssignmentServiceImpl(AssignmentRepository assignmentRepository,
                                 AssignmentReservationRepository reservationRepository,
                                 AmbulanceRepository ambulanceRepository,
                                 EmergencyReportRepository reportRepository,
                                 ApplicationEventPublisher applicationEvents,
                                 DispatchEventPublisher events,
                                 StatusHistoryService statusHistory,
                                 @Value("${rescuelink.assignment.response-timeout-seconds:30}")
                                 int responseTimeoutSeconds) {
        this.assignmentRepository = assignmentRepository;
        this.reservationRepository = reservationRepository;
        this.ambulanceRepository = ambulanceRepository;
        this.reportRepository = reportRepository;
        this.applicationEvents = applicationEvents;
        this.events = events;
        this.statusHistory = statusHistory;
        this.responseTimeoutSeconds = responseTimeoutSeconds;
    }

    @Override
    @Transactional
    public AssignmentResponse create(CreateAssignmentRequest request) {
        EmergencyReport report = reportRepository.findById(request.reportId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Report " + request.reportId() + " not found"));
        if (report.getStatus() != ReportStatus.PENDING) {
            throw new ConflictException("REPORT_NOT_PENDING",
                    "Report " + request.reportId() + " is not PENDING");
        }

        Instant now = Instant.now();
        // Conditional reservation: succeeds for exactly one caller.
        int reserved = reservationRepository.reserve(
                request.ambulanceId(), AmbulanceStatus.ASSIGNED, AmbulanceStatus.AT_HOSPITAL, now);
        if (reserved != 1) {
            throw new ConflictException("AMBULANCE_NOT_AVAILABLE",
                    "Ambulance " + request.ambulanceId()
                            + " is not reachable and idle at the hospital");
        }

        // The reservation cleared the persistence context; reload the report to update it.
        EmergencyReport managedReport = reportRepository.findById(request.reportId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Report " + request.reportId() + " not found"));
        managedReport.setStatus(ReportStatus.ASSIGNED);
        reportRepository.save(managedReport);

        Ambulance ambulance = ambulanceRepository.getReferenceById(request.ambulanceId());
        Assignment assignment = new Assignment();
        assignment.setReport(managedReport);
        assignment.setAmbulance(ambulance);
        assignment.setStatus(AssignmentStatus.AWAITING_RESPONSE);
        assignment.setAssignedAt(now);
        assignment.setResponseDeadline(now.plusSeconds(responseTimeoutSeconds));
        Assignment saved = assignmentRepository.save(assignment);

        // Record the reservation transition (AT_HOSPITAL -> ASSIGNED) for the audit trail.
        statusHistory.recordTransition(
                ambulance, saved, AmbulanceStatus.AT_HOSPITAL, AmbulanceStatus.ASSIGNED);

        // After commit: tell dashboards, then let Member 5's dispatch jobs start
        // concurrent TLS delivery and the 30 s response timer.
        afterCommit(() -> {
            events.publishAssignmentUpdated(saved);
            applicationEvents.publishEvent(new AssignmentReservedEvent(saved));
        });

        return AssignmentResponse.from(saved);
    }

    /**
     * Run {@code action} once the surrounding transaction commits, so listeners
     * (SSE, TLS delivery) never see a change that later rolls back. If there is
     * no active transaction (e.g. in a unit test) run it immediately.
     */
    private void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    @Override
    @Transactional
    public AssignmentResponse release(Long assignmentId, AssignmentStatus outcome) {
        if (outcome != AssignmentStatus.DECLINED && outcome != AssignmentStatus.TIMED_OUT) {
            throw new IllegalArgumentException(
                    "Release outcome must be DECLINED or TIMED_OUT, was " + outcome);
        }

        Assignment assignment = assignmentRepository.findById(assignmentId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Assignment " + assignmentId + " not found"));

        // Idempotent: a late or duplicate decline/timeout for an assignment that
        // already settled changes nothing (api-contract section 8).
        if (assignment.getStatus() != AssignmentStatus.AWAITING_RESPONSE) {
            return AssignmentResponse.from(assignment);
        }

        Instant now = Instant.now();
        Instant deadline = assignment.getResponseDeadline();
        if (deadline != null) {
            if (outcome == AssignmentStatus.TIMED_OUT && now.isBefore(deadline)) {
                throw new ConflictException("RESPONSE_WINDOW_OPEN",
                        "Assignment " + assignmentId + " is still inside its response window");
            }
            if (outcome == AssignmentStatus.DECLINED && now.isAfter(deadline)) {
                throw new ConflictException("RESPONSE_DEADLINE_PASSED",
                        "The response deadline for assignment " + assignmentId + " has passed");
            }
        }

        String ambulanceId = assignment.getAmbulance().getId();
        Long reportId = assignment.getReport().getId();

        // Claim the assignment with a conditional update. If a concurrent
        // decline, timeout or accept settled it first, back off without
        // touching the ambulance or report.
        int settled = reservationRepository.settle(
                assignmentId, outcome, AssignmentStatus.AWAITING_RESPONSE, now);
        if (settled != 1) {
            return AssignmentResponse.from(assignmentRepository.findById(assignmentId)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Assignment " + assignmentId + " not found")));
        }

        // Conditional release mirrors the reservation: free the ambulance only
        // if it is still ASSIGNED.
        boolean ambulanceFreed = reservationRepository.release(
                ambulanceId, AmbulanceStatus.AT_HOSPITAL, AmbulanceStatus.ASSIGNED, now) == 1;

        // The updates above cleared the persistence context; reload to modify.
        EmergencyReport managedReport = reportRepository.findById(reportId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Report " + reportId + " not found"));
        boolean reportReturned = managedReport.getStatus() == ReportStatus.ASSIGNED;
        if (reportReturned) {
            managedReport.setStatus(ReportStatus.PENDING);
            reportRepository.save(managedReport);
        }

        Assignment saved = assignmentRepository.findById(assignmentId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Assignment " + assignmentId + " not found"));

        // Only record the ASSIGNED -> AT_HOSPITAL transition if it happened.
        if (ambulanceFreed) {
            Ambulance ambulance = ambulanceRepository.getReferenceById(ambulanceId);
            statusHistory.recordTransition(
                    ambulance, saved, AmbulanceStatus.ASSIGNED, AmbulanceStatus.AT_HOSPITAL);
        }

        StringBuilder message = new StringBuilder("Assignment ")
                .append(assignmentId).append(' ').append(outcome).append("; report ").append(reportId)
                .append(reportReturned ? " returned to PENDING" : " left " + managedReport.getStatus());
        if (!ambulanceFreed) {
            message.append("; ambulance ").append(ambulanceId).append(" was no longer ASSIGNED");
        }
        String alertCode = outcome == AssignmentStatus.DECLINED
                ? "ASSIGNMENT_DECLINED" : "ASSIGNMENT_TIMED_OUT";
        afterCommit(() -> {
            events.publishAssignmentUpdated(saved);
            events.publishAlert(alertCode, message.toString());
        });

        return AssignmentResponse.from(saved);
    }

    @Override
    @Transactional
    public boolean accept(Long assignmentId) {
        Instant now = Instant.now();
        int settled = reservationRepository.settle(
                assignmentId, AssignmentStatus.ACCEPTED, AssignmentStatus.AWAITING_RESPONSE, now);
        if (settled != 1) {
            // Already declined, timed out or accepted by a concurrent call.
            return false;
        }

        // The conditional update cleared the persistence context; reload.
        Assignment saved = assignmentRepository.findById(assignmentId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Assignment " + assignmentId + " not found"));

        Ambulance ambulance = saved.getAmbulance();
        AmbulanceStatus previous = ambulance.getStatus();
        ambulance.setStatus(AmbulanceStatus.ON_EMERGENCY);
        ambulanceRepository.save(ambulance);
        statusHistory.recordTransition(ambulance, saved, previous, AmbulanceStatus.ON_EMERGENCY);

        EmergencyReport report = saved.getReport();
        if (report.getStatus() == ReportStatus.ASSIGNED) {
            report.setStatus(ReportStatus.IN_PROGRESS);
            reportRepository.save(report);
        }

        afterCommit(() -> events.publishAssignmentUpdated(saved));
        return true;
    }

    @Override
    @Transactional(readOnly = true)
    public List<AssignmentResponse> list(boolean activeOnly) {
        return assignmentRepository.findAll().stream()
                .filter(assignment -> !activeOnly || ACTIVE_STATUSES.contains(assignment.getStatus()))
                .sorted(Comparator.comparing(Assignment::getAssignedAt,
                        Comparator.nullsLast(Comparator.naturalOrder())).reversed())
                .map(AssignmentResponse::from)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public AssignmentResponse get(Long id) {
        return assignmentRepository.findById(id)
                .map(AssignmentResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("Assignment " + id + " not found"));
    }

    @Override
    @Transactional(readOnly = true)
    public List<AssignmentResponse> historyForReport(Long reportId) {
        if (!reportRepository.existsById(reportId)) {
            throw new ResourceNotFoundException("Report " + reportId + " not found");
        }
        return assignmentRepository.findAll().stream()
                .filter(assignment -> assignment.getReport() != null
                        && reportId.equals(assignment.getReport().getId()))
                .sorted(Comparator.comparing(Assignment::getAssignedAt,
                        Comparator.nullsLast(Comparator.naturalOrder())).reversed())
                .map(AssignmentResponse::from)
                .toList();
    }
}
