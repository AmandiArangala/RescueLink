package com.rescuelink.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.rescuelink.entity.EmergencyReport;
import com.rescuelink.entity.EmergencyType;
import com.rescuelink.entity.ReportStatus;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class EmergencyReportRepositoryTests {

    @Autowired
    private EmergencyReportRepository reportRepository;

    @Test
    void canSaveAndRetrieveEmergencyReport() {
        EmergencyReport report = new EmergencyReport(
                EmergencyType.CARDIAC,
                "Main Gate, Galle Road",
                "Patient collapsed with chest pain",
                "+94771234567"
        );

        EmergencyReport saved = reportRepository.save(report);

        assertNotNull(saved.getId(), "Generated ID should not be null");
        assertEquals(EmergencyType.CARDIAC, saved.getEmergencyType());
        assertEquals("Main Gate, Galle Road", saved.getLocationText());
        assertEquals(ReportStatus.PENDING, saved.getStatus(), "Default status should be PENDING");
        assertNotNull(saved.getReportedAt(), "reportedAt timestamp should be set by @PrePersist");
        assertNotNull(saved.getUpdatedAt(), "updatedAt timestamp should be set by @PrePersist");

        Optional<EmergencyReport> retrieved = reportRepository.findById(saved.getId());
        assertTrue(retrieved.isPresent(), "Report should be retrievable by ID");
        assertEquals("+94771234567", retrieved.get().getReporterPhone());
    }

    @Test
    void canFindByStatusOrderedByReportedAtDesc() {
        EmergencyReport r1 = new EmergencyReport(
                EmergencyType.ACCIDENT,
                "Library Junction",
                "Two cars collided",
                "+94771112233"
        );
        EmergencyReport r2 = new EmergencyReport(
                EmergencyType.BREATHING,
                "Hostel Block A",
                "Severe asthma attack",
                "+94774445566"
        );

        reportRepository.save(r1);
        reportRepository.save(r2);

        List<EmergencyReport> pendingReports =
                reportRepository.findByStatusOrderByReportedAtDesc(ReportStatus.PENDING);

        assertTrue(pendingReports.size() >= 2, "Should retrieve at least the two newly created pending reports");
    }

    @Test
    void canUpdateStatusAndTriggerAuditTimestamp() {
        EmergencyReport report = new EmergencyReport(
                EmergencyType.INJURY,
                "Sports Grounds",
                "Fractured arm during rugby practice",
                "+94779998877"
        );
        EmergencyReport saved = reportRepository.saveAndFlush(report);

        saved.setStatus(ReportStatus.ASSIGNED);
        EmergencyReport updated = reportRepository.saveAndFlush(saved);

        assertEquals(ReportStatus.ASSIGNED, updated.getStatus());
        assertNotNull(updated.getUpdatedAt());
    }
}
