package com.rescuelink.service;

import com.rescuelink.dto.ReportLookupResponse;
import com.rescuelink.entity.EmergencyReport;
import com.rescuelink.exception.ResourceNotFoundException;
import com.rescuelink.repository.AssignmentRepository;
import com.rescuelink.repository.EmergencyReportRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** "Find my report" from another device: reference + phone number. */
class ReportLookupTests {

    private final EmergencyReportRepository reports = mock(EmergencyReportRepository.class);
    private final AssignmentRepository assignments = mock(AssignmentRepository.class);
    private EmergencyReportServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new EmergencyReportServiceImpl(
                reports, assignments, mock(ApplicationEventPublisher.class));
        EmergencyReport report = new EmergencyReport();
        report.setId(71L);
        report.setReporterPhone("+94 77 123 4567");
        report.setTrackingToken("6d299f1a049a4e058e8fd638221dbae5");
        when(reports.findById(71L)).thenReturn(Optional.of(report));
        when(reports.findById(72L)).thenReturn(Optional.empty());
    }

    @Test
    void findsTheReportWhenReferenceAndPhoneMatch() {
        ReportLookupResponse found = service.findByReferenceAndPhone("RPT-0071", "077-123-4567");
        assertEquals("RPT-0071", found.reference());
        assertEquals("6d299f1a049a4e058e8fd638221dbae5", found.trackingToken());
    }

    @Test
    void acceptsTheReferenceAndPhoneInCommonFormats() {
        for (String reference : new String[] {"RPT-0071", "rpt 71", "#71", "71"}) {
            for (String phone : new String[] {"0771234567", "+94771234567", "0094 77 123 4567", "771234567"}) {
                assertEquals("RPT-0071", service.findByReferenceAndPhone(reference, phone).reference(),
                        reference + " / " + phone);
            }
        }
    }

    @Test
    void wrongPhoneLooksTheSameAsAnUnknownReport() {
        ResourceNotFoundException wrongPhone = assertThrows(ResourceNotFoundException.class,
                () -> service.findByReferenceAndPhone("RPT-0071", "0779999999"));
        ResourceNotFoundException unknown = assertThrows(ResourceNotFoundException.class,
                () -> service.findByReferenceAndPhone("RPT-0072", "0771234567"));
        assertEquals(unknown.getMessage(), wrongPhone.getMessage());
        assertThrows(ResourceNotFoundException.class, () -> service.findByReferenceAndPhone("RPT-", "0771234567"));
    }

    @Test
    void normalizesPhoneNumbersAndReferences() {
        assertEquals("0771234567", EmergencyReportServiceImpl.normalizePhone("+94 77 123 4567"));
        assertEquals("0771234567", EmergencyReportServiceImpl.normalizePhone("(077) 123-4567"));
        assertEquals("", EmergencyReportServiceImpl.normalizePhone(null));
        assertEquals(71L, EmergencyReportServiceImpl.parseReference("RPT-0071"));
        assertNull(EmergencyReportServiceImpl.parseReference("RPT"));
    }

    @Test
    void trackingShowsMissionCompleteBeforeTheDispatcherCloses() {
        EmergencyReport report = new EmergencyReport();
        report.setId(102L);
        report.setStatus(com.rescuelink.entity.ReportStatus.IN_PROGRESS);
        when(reports.findByTrackingToken("tok")).thenReturn(Optional.of(report));

        when(assignments.existsByReportIdAndStatus(102L,
                com.rescuelink.entity.Assignment.AssignmentStatus.COMPLETED)).thenReturn(false);
        assertEquals("CREW_RESPONDING", service.trackReport("tok").stage());

        when(assignments.existsByReportIdAndStatus(102L,
                com.rescuelink.entity.Assignment.AssignmentStatus.COMPLETED)).thenReturn(true);
        assertEquals("MISSION_COMPLETE", service.trackReport("tok").stage());
        assertEquals(com.rescuelink.entity.ReportStatus.IN_PROGRESS, service.trackReport("tok").status());
    }
}
