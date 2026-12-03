package com.rescuelink.dto;

import com.rescuelink.entity.EmergencyReport;
import com.rescuelink.entity.EmergencyType;
import com.rescuelink.entity.ReportStatus;
import java.time.Instant;

/**
 * Output DTO for emergency report responses.
 * Matches docs/api-contract.md (Section 2).
 */
public record EmergencyReportResponse(
        Long id,
        EmergencyType emergencyType,
        String locationText,
        String description,
        String reporterPhone,
        ReportStatus status,
        Instant reportedAt,
        Instant updatedAt,
        String trackingToken
) {
    /**
     * Map from JPA EmergencyReport entity to immutable EmergencyReportResponse record.
     */
    public static EmergencyReportResponse fromEntity(EmergencyReport entity) {
        if (entity == null) {
            return null;
        }
        return new EmergencyReportResponse(
                entity.getId(),
                entity.getEmergencyType(),
                entity.getLocationText(),
                entity.getDescription(),
                entity.getReporterPhone(),
                entity.getStatus(),
                entity.getReportedAt(),
                entity.getUpdatedAt(),
                entity.getTrackingToken()
        );
    }
}
