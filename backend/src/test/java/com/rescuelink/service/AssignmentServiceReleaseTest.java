package com.rescuelink.service;

import com.rescuelink.dto.AssignmentDtos.AssignmentResponse;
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
import com.rescuelink.tls.AssignmentDeliveryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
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
    private AssignmentDeliveryService deliveryService;
    @Mock
    private DispatchEventPublisher events;
    @Mock
    private StatusHistoryRepository statusHistoryRepository;

    private AssignmentServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new AssignmentServiceImpl(
                assignmentRepository, reservationRepository, ambulanceRepository,
                reportRepository, deliveryService, events,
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

    @Test
    void declineFreesAmbulanceReturnsReportToPendingAndRecordsHistory() {
        Assignment assignment = awaitingAssignment();
        when(assignmentRepository.findById(7L)).thenReturn(Optional.of(assignment));
        when(reportRepository.findById(12L)).thenReturn(Optional.of(assignment.getReport()));
        when(assignmentRepository.save(any(Assignment.class))).thenAnswer(inv -> inv.getArgument(0));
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
        verify(events).publishAlert(eq("ASSIGNMENT_DECLINED"), any(String.class));
    }

    @Test
    void timeoutUsesTimedOutOutcomeAndAlert() {
        Assignment assignment = awaitingAssignment();
        when(assignmentRepository.findById(7L)).thenReturn(Optional.of(assignment));
        when(reportRepository.findById(12L)).thenReturn(Optional.of(assignment.getReport()));
        when(assignmentRepository.save(any(Assignment.class))).thenAnswer(inv -> inv.getArgument(0));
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
    void nonReleaseOutcomeIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> service.release(7L, AssignmentStatus.ACCEPTED));
    }
}
