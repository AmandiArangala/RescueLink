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
import com.rescuelink.tls.AssignmentDeliveryService;
import org.springframework.beans.factory.annotation.Value;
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
 * grab the same ambulance. TLS delivery to the simulator is scheduled for
 * <em>after</em> the commit, exactly as api-contract section 3 requires.</p>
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
    private final AssignmentDeliveryService deliveryService;
    private final DispatchEventPublisher events;
    private final StatusHistoryService statusHistory;
    private final int responseTimeoutSeconds;

    public AssignmentServiceImpl(AssignmentRepository assignmentRepository,
                                 AssignmentReservationRepository reservationRepository,
                                 AmbulanceRepository ambulanceRepository,
                                 EmergencyReportRepository reportRepository,
                                 AssignmentDeliveryService deliveryService,
                                 DispatchEventPublisher events,
                                 StatusHistoryService statusHistory,
                                 @Value("${rescuelink.assignment.response-timeout-seconds:30}")
                                 int responseTimeoutSeconds) {
        this.assignmentRepository = assignmentRepository;
        this.reservationRepository = reservationRepository;
        this.ambulanceRepository = ambulanceRepository;
        this.reportRepository = reportRepository;
        this.deliveryService = deliveryService;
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

        events.publishAssignmentUpdated(saved);
        deliverAfterCommit(saved);

        return AssignmentResponse.from(saved);
    }

    /**
     * Schedule TLS delivery once the surrounding transaction commits. If there is
     * no active transaction (e.g. in a unit test) deliver immediately.
     */
    private void deliverAfterCommit(Assignment assignment) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    deliveryService.deliver(assignment);
                }
            });
        } else {
            deliveryService.deliver(assignment);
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
        String ambulanceId = assignment.getAmbulance().getId();
        Long reportId = assignment.getReport().getId();

        // Conditional release mirrors the reservation: free the ambulance only
        // if it is still ASSIGNED. This clears the persistence context.
        reservationRepository.release(
                ambulanceId, AmbulanceStatus.AT_HOSPITAL, AmbulanceStatus.ASSIGNED, now);

        // Reload entities after the clearing update to make managed changes.
        EmergencyReport managedReport = reportRepository.findById(reportId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Report " + reportId + " not found"));
        if (managedReport.getStatus() == ReportStatus.ASSIGNED) {
            managedReport.setStatus(ReportStatus.PENDING);
            reportRepository.save(managedReport);
        }

        Assignment managedAssignment = assignmentRepository.findById(assignmentId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Assignment " + assignmentId + " not found"));
        managedAssignment.setStatus(outcome);
        managedAssignment.setRespondedAt(now);
        Assignment saved = assignmentRepository.save(managedAssignment);

        Ambulance ambulance = ambulanceRepository.getReferenceById(ambulanceId);
        statusHistory.recordTransition(
                ambulance, saved, AmbulanceStatus.ASSIGNED, AmbulanceStatus.AT_HOSPITAL);

        events.publishAssignmentUpdated(saved);
        events.publishAlert(
                outcome == AssignmentStatus.DECLINED ? "ASSIGNMENT_DECLINED" : "ASSIGNMENT_TIMED_OUT",
                "Assignment " + assignmentId + " " + outcome + "; report " + reportId
                        + " returned to PENDING");

        return AssignmentResponse.from(saved);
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
