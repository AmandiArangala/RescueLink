package com.rescuelink.service;

import com.rescuelink.dto.AssignmentDtos.AssignmentResponse;
import com.rescuelink.dto.AssignmentDtos.CreateAssignmentRequest;
import com.rescuelink.entity.Ambulance;
import com.rescuelink.entity.Ambulance.AmbulanceStatus;
import com.rescuelink.entity.Assignment;
import com.rescuelink.entity.Assignment.AssignmentStatus;
import com.rescuelink.entity.EmergencyReport;
import com.rescuelink.entity.EmergencyType;
import com.rescuelink.entity.ReportStatus;
import com.rescuelink.repository.AmbulanceRepository;
import com.rescuelink.repository.AssignmentRepository;
import com.rescuelink.repository.AssignmentReservationRepository;
import com.rescuelink.repository.EmergencyReportRepository;
import com.rescuelink.repository.StatusHistoryRepository;
import com.rescuelink.service.AssignmentExceptions.ConflictException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Member 2 - unit tests for the reservation release path
 * ({@link AssignmentServiceImpl#release}, api-contract section 8 step 7).
 */
@ExtendWith(MockitoExtension.class)
class AssignmentServiceReleaseTest {

    @Mock
    private AssignmentRepository assignmentRepository;
    @Mock
    private AssignmentReservationRepository reservationRepository;
    @Mock
    private AmbulanceRepository ambulanceRepository;
    @Mock
    private EmergencyReportRepository reportRepository;
    @Mock
    private ApplicationEventPublisher applicationEvents;
    @Mock
    private DispatchEventPublisher events;
    @Mock
    private StatusHistoryRepository statusHistoryRepository;

    private AssignmentServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new AssignmentServiceImpl(
                assignmentRepository, reservationRepository, ambulanceRepository,
                reportRepository, applicationEvents, events,
                new StatusHistoryService(statusHistoryRepository), 30);
    }

    private static Assignment awaitingAssignment() {
        Ambulance ambulance = new Ambulance("AMB-02", "Ambulance unit 2");
        ambulance.setStatus(AmbulanceStatus.ASSIGNED);

        EmergencyReport report = new EmergencyReport(
                EmergencyType.CARDIAC, "Main St", "chest pain", "0771234567");
        report.setId(12L);
        report.setStatus(ReportStatus.ASSIGNED);

        Assignment assignment = new Assignment();
        assignment.setId(7L);
        assignment.setAmbulance(ambulance);
        assignment.setReport(report);
        assignment.setStatus(AssignmentStatus.AWAITING_RESPONSE);
        return assignment;
    }

    /** Make {@code settle} behave like the database: flip the row and report 1. */
    private void settleSucceeds(Assignment assignment) {
        when(reservationRepository.settle(eq(7L), any(), eq(AssignmentStatus.AWAITING_RESPONSE), any()))
                .thenAnswer(inv -> {
                    assignment.setStatus(inv.getArgument(1));
                    assignment.setRespondedAt(inv.getArgument(3));
                    return 1;
                });
    }

    @Test
    void declineFreesAmbulanceReturnsReportToPendingAndRecordsHistory() {
        Assignment assignment = awaitingAssignment();
        assignment.setResponseDeadline(Instant.now().plusSeconds(20));
        when(assignmentRepository.findById(7L)).thenReturn(Optional.of(assignment));
        when(reportRepository.findById(12L)).thenReturn(Optional.of(assignment.getReport()));
        settleSucceeds(assignment);
        when(reservationRepository.release(eq("AMB-02"), any(), any(), any())).thenReturn(1);
        when(ambulanceRepository.getReferenceById("AMB-02")).thenReturn(assignment.getAmbulance());

        AssignmentResponse response = service.release(7L, AssignmentStatus.DECLINED);

        assertEquals("DECLINED", response.status());
        assertEquals(AssignmentStatus.DECLINED, assignment.getStatus());
        assertNotNull(assignment.getRespondedAt());
        assertEquals(ReportStatus.PENDING, assignment.getReport().getStatus());

        verify(reservationRepository).release(
                eq("AMB-02"), eq(AmbulanceStatus.AT_HOSPITAL), eq(AmbulanceStatus.ASSIGNED), any(Instant.class));
        verify(statusHistoryRepository).save(any());
        verify(events).publishAssignmentUpdated(assignment);
        verify(events).publishAlert(eq("ASSIGNMENT_DECLINED"), contains("returned to PENDING"));
    }

    @Test
    void timeoutUsesTimedOutOutcomeAndAlert() {
        Assignment assignment = awaitingAssignment();
        assignment.setResponseDeadline(Instant.now().minusSeconds(1));
        when(assignmentRepository.findById(7L)).thenReturn(Optional.of(assignment));
        when(reportRepository.findById(12L)).thenReturn(Optional.of(assignment.getReport()));
        settleSucceeds(assignment);
        when(reservationRepository.release(eq("AMB-02"), any(), any(), any())).thenReturn(1);
        when(ambulanceRepository.getReferenceById("AMB-02")).thenReturn(assignment.getAmbulance());

        AssignmentResponse response = service.release(7L, AssignmentStatus.TIMED_OUT);

        assertEquals("TIMED_OUT", response.status());
        verify(events).publishAlert(eq("ASSIGNMENT_TIMED_OUT"), any(String.class));
    }

    @Test
    void settledAssignmentIsIgnored() {
        Assignment assignment = awaitingAssignment();
        assignment.setStatus(AssignmentStatus.ACCEPTED);
        when(assignmentRepository.findById(7L)).thenReturn(Optional.of(assignment));

        AssignmentResponse response = service.release(7L, AssignmentStatus.TIMED_OUT);

        assertEquals("ACCEPTED", response.status());
        verify(reservationRepository, never()).release(any(), any(), any(), any());
        verify(reportRepository, never()).save(any());
        verify(events, never()).publishAssignmentUpdated(any());
    }

    @Test
    void lostRaceForAssignmentChangesNothingElse() {
        Assignment assignment = awaitingAssignment();
        Assignment acceptedMeanwhile = awaitingAssignment();
        acceptedMeanwhile.setStatus(AssignmentStatus.ACCEPTED);
        when(assignmentRepository.findById(7L))
                .thenReturn(Optional.of(assignment))
                .thenReturn(Optional.of(acceptedMeanwhile));
        when(reservationRepository.settle(eq(7L), any(), any(), any())).thenReturn(0);

        AssignmentResponse response = service.release(7L, AssignmentStatus.TIMED_OUT);

        assertEquals("ACCEPTED", response.status());
        verify(reservationRepository, never()).release(any(), any(), any(), any());
        verify(reportRepository, never()).save(any());
        verify(statusHistoryRepository, never()).save(any());
        verify(events, never()).publishAssignmentUpdated(any());
        verify(events, never()).publishAlert(any(), any());
    }

    @Test
    void ambulanceNoLongerAssignedSkipsHistoryAndSaysSo() {
        Assignment assignment = awaitingAssignment();
        when(assignmentRepository.findById(7L)).thenReturn(Optional.of(assignment));
        when(reportRepository.findById(12L)).thenReturn(Optional.of(assignment.getReport()));
        settleSucceeds(assignment);
        when(reservationRepository.release(eq("AMB-02"), any(), any(), any())).thenReturn(0);

        AssignmentResponse response = service.release(7L, AssignmentStatus.DECLINED);

        assertEquals("DECLINED", response.status());
        assertEquals(ReportStatus.PENDING, assignment.getReport().getStatus());
        verify(statusHistoryRepository, never()).save(any());
        verify(events).publishAlert(eq("ASSIGNMENT_DECLINED"), contains("no longer ASSIGNED"));
    }

    @Test
    void reportNotAssignedIsLeftAloneAndAlertSaysSo() {
        Assignment assignment = awaitingAssignment();
        assignment.getReport().setStatus(ReportStatus.CANCELLED);
        when(assignmentRepository.findById(7L)).thenReturn(Optional.of(assignment));
        when(reportRepository.findById(12L)).thenReturn(Optional.of(assignment.getReport()));
        settleSucceeds(assignment);
        when(reservationRepository.release(eq("AMB-02"), any(), any(), any())).thenReturn(1);
        when(ambulanceRepository.getReferenceById("AMB-02")).thenReturn(assignment.getAmbulance());

        service.release(7L, AssignmentStatus.DECLINED);

        assertEquals(ReportStatus.CANCELLED, assignment.getReport().getStatus());
        verify(reportRepository, never()).save(any());
        verify(events).publishAlert(eq("ASSIGNMENT_DECLINED"), contains("left CANCELLED"));
    }

    @Test
    void timeoutBeforeDeadlineIsRejected() {
        Assignment assignment = awaitingAssignment();
        assignment.setResponseDeadline(Instant.now().plusSeconds(25));
        when(assignmentRepository.findById(7L)).thenReturn(Optional.of(assignment));

        ConflictException error = assertThrows(ConflictException.class,
                () -> service.release(7L, AssignmentStatus.TIMED_OUT));

        assertEquals("RESPONSE_WINDOW_OPEN", error.getCode());
        verify(reservationRepository, never()).settle(any(), any(), any(), any());
    }

    @Test
    void declineAfterDeadlineIsRejected() {
        Assignment assignment = awaitingAssignment();
        assignment.setResponseDeadline(Instant.now().minusSeconds(1));
        when(assignmentRepository.findById(7L)).thenReturn(Optional.of(assignment));

        ConflictException error = assertThrows(ConflictException.class,
                () -> service.release(7L, AssignmentStatus.DECLINED));

        assertEquals("RESPONSE_DEADLINE_PASSED", error.getCode());
        verify(reservationRepository, never()).settle(any(), any(), any(), any());
    }

    @Test
    void acceptMovesAmbulanceOnEmergencyAndReportInProgress() {
        Assignment assignment = awaitingAssignment();
        settleSucceeds(assignment);
        when(assignmentRepository.findById(7L)).thenReturn(Optional.of(assignment));

        boolean won = service.accept(7L);

        assertTrue(won);
        assertEquals(AssignmentStatus.ACCEPTED, assignment.getStatus());
        assertEquals(AmbulanceStatus.ON_EMERGENCY, assignment.getAmbulance().getStatus());
        assertEquals(ReportStatus.IN_PROGRESS, assignment.getReport().getStatus());
        verify(statusHistoryRepository).save(any());
        verify(events).publishAssignmentUpdated(assignment);
    }

    @Test
    void acceptThatLosesTheRaceChangesNothing() {
        when(reservationRepository.settle(eq(7L), eq(AssignmentStatus.ACCEPTED), any(), any())).thenReturn(0);

        boolean won = service.accept(7L);

        assertFalse(won);
        verify(ambulanceRepository, never()).save(any());
        verify(reportRepository, never()).save(any());
        verify(events, never()).publishAssignmentUpdated(any());
    }

    @Test
    void nonReleaseOutcomeIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> service.release(7L, AssignmentStatus.ACCEPTED));
    }

    @Test
    void createRecordsWhichDispatcherMadeTheAssignment() {
        EmergencyReport report = new EmergencyReport(
                EmergencyType.CARDIAC, "Main St", "chest pain", "0771234567");
        report.setId(12L);
        report.setStatus(ReportStatus.PENDING);
        when(reportRepository.findById(12L)).thenReturn(Optional.of(report));
        when(reservationRepository.reserve(eq("AMB-02"), eq(AmbulanceStatus.ASSIGNED),
                eq(AmbulanceStatus.AT_HOSPITAL), any(Instant.class))).thenReturn(1);
        when(ambulanceRepository.getReferenceById("AMB-02"))
                .thenReturn(new Ambulance("AMB-02", "Ambulance unit 2"));
        when(assignmentRepository.save(any(Assignment.class))).thenAnswer(call -> call.getArgument(0));

        AssignmentResponse created = service.create(new CreateAssignmentRequest(12L, "AMB-02"), "dispatcher");

        assertEquals("dispatcher", created.assignedBy());
        assertEquals("AWAITING_RESPONSE", created.status());
    }
}
