package com.rescuelink.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.rescuelink.dto.CreateReportRequest;
import com.rescuelink.dto.EmergencyReportResponse;
import com.rescuelink.dto.FormOptionsResponse;
import com.rescuelink.entity.Assignment;
import com.rescuelink.entity.EmergencyReport;
import com.rescuelink.entity.EmergencyType;
import com.rescuelink.entity.ReportStatus;
import com.rescuelink.event.ReportCreatedEvent;
import com.rescuelink.event.ReportUpdatedEvent;
import com.rescuelink.exception.ResourceNotFoundException;
import com.rescuelink.repository.AssignmentRepository;
import com.rescuelink.repository.EmergencyReportRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class EmergencyReportServiceTest {

    @Mock
    private EmergencyReportRepository reportRepository;

    @Mock
    private AssignmentRepository assignmentRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private EmergencyReportServiceImpl reportService;

    private EmergencyReport sampleReport;

    @BeforeEach
    void setUp() {
        sampleReport = new EmergencyReport(
                EmergencyType.ACCIDENT,
                "Main Gate, Galle Road",
                "Two cars collided",
                "+94771234567"
        );
        sampleReport.setId(1L);
        sampleReport.setStatus(ReportStatus.PENDING);
        sampleReport.setReportedAt(Instant.now());
    }

    @Test
    void createReport_shouldSaveWithPendingStatus() {
        CreateReportRequest request = new CreateReportRequest(
                EmergencyType.ACCIDENT,
                "Main Gate, Galle Road",
                "Two cars collided",
                "+94771234567"
        );

        when(reportRepository.save(any(EmergencyReport.class))).thenAnswer(invocation -> {
            EmergencyReport r = invocation.getArgument(0);
            r.setId(10L);
            return r;
        });

        EmergencyReportResponse response = reportService.createReport(request);

        assertNotNull(response);
        assertEquals(10L, response.id());
        assertEquals(EmergencyType.ACCIDENT, response.emergencyType());
        assertEquals(ReportStatus.PENDING, response.status());
        verify(reportRepository).save(any(EmergencyReport.class));
        verify(eventPublisher).publishEvent(any(ReportCreatedEvent.class));
    }

    @Test
    void getReports_filteredByStatus_shouldCallRepositoryStatusQuery() {
        when(reportRepository.findByStatusOrderByReportedAtDesc(ReportStatus.PENDING))
                .thenReturn(List.of(sampleReport));

        List<EmergencyReportResponse> results = reportService.getReports(ReportStatus.PENDING);

        assertEquals(1, results.size());
        assertEquals(ReportStatus.PENDING, results.get(0).status());
        verify(reportRepository).findByStatusOrderByReportedAtDesc(ReportStatus.PENDING);
    }

    @Test
    void getReports_unfiltered_shouldCallFindAll() {
        when(reportRepository.findAllByOrderByReportedAtDesc())
                .thenReturn(List.of(sampleReport));

        List<EmergencyReportResponse> results = reportService.getReports(null);

        assertEquals(1, results.size());
        verify(reportRepository).findAllByOrderByReportedAtDesc();
    }

    @Test
    void getReportById_found_shouldReturnResponse() {
        when(reportRepository.findById(1L)).thenReturn(Optional.of(sampleReport));

        EmergencyReportResponse response = reportService.getReportById(1L);

        assertNotNull(response);
        assertEquals(1L, response.id());
    }

    @Test
    void getReportById_notFound_shouldThrowException() {
        when(reportRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> reportService.getReportById(99L));
    }

    @Test
    void resolveReport_inProgressWithCompletedAssignment_shouldTransitionToResolved() {
        sampleReport.setStatus(ReportStatus.IN_PROGRESS);
        when(reportRepository.findById(1L)).thenReturn(Optional.of(sampleReport));
        when(assignmentRepository.existsByReportIdAndStatus(1L, Assignment.AssignmentStatus.COMPLETED))
                .thenReturn(true);
        when(reportRepository.save(any(EmergencyReport.class))).thenAnswer(i -> i.getArgument(0));

        EmergencyReportResponse response = reportService.resolveReport(1L);

        assertEquals(ReportStatus.RESOLVED, response.status());
        verify(reportRepository).save(sampleReport);
        verify(eventPublisher).publishEvent(any(ReportUpdatedEvent.class));
    }

    @Test
    void resolveReport_inProgressWithoutCompletedAssignment_shouldThrowIllegalStateException() {
        sampleReport.setStatus(ReportStatus.IN_PROGRESS);
        when(reportRepository.findById(1L)).thenReturn(Optional.of(sampleReport));
        when(assignmentRepository.existsByReportIdAndStatus(1L, Assignment.AssignmentStatus.COMPLETED))
                .thenReturn(false);

        assertThrows(IllegalStateException.class, () -> reportService.resolveReport(1L));
    }

    @Test
    void resolveReport_notInProgress_shouldThrowIllegalStateException() {
        sampleReport.setStatus(ReportStatus.PENDING);
        when(reportRepository.findById(1L)).thenReturn(Optional.of(sampleReport));

        assertThrows(IllegalStateException.class, () -> reportService.resolveReport(1L));
    }

    @Test
    void cancelReport_pending_shouldTransitionToCancelled() {
        sampleReport.setStatus(ReportStatus.PENDING);
        when(reportRepository.findById(1L)).thenReturn(Optional.of(sampleReport));
        when(reportRepository.save(any(EmergencyReport.class))).thenAnswer(i -> i.getArgument(0));

        EmergencyReportResponse response = reportService.cancelReport(1L);

        assertEquals(ReportStatus.CANCELLED, response.status());
        verify(reportRepository).save(sampleReport);
        verify(eventPublisher).publishEvent(any(ReportUpdatedEvent.class));
    }

    @Test
    void cancelReport_notPending_shouldThrowIllegalStateException() {
        sampleReport.setStatus(ReportStatus.ASSIGNED);
        when(reportRepository.findById(1L)).thenReturn(Optional.of(sampleReport));

        assertThrows(IllegalStateException.class, () -> reportService.cancelReport(1L));
    }

    @Test
    void getFormOptions_shouldReturnTypesAndPredefinedLocations() {
        FormOptionsResponse options = reportService.getFormOptions();

        assertNotNull(options);
        assertFalse(options.emergencyTypes().isEmpty());
        assertFalse(options.predefinedLocations().isEmpty());
    }
}
