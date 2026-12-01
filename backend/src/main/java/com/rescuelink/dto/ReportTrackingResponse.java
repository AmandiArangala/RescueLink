package com.rescuelink.dto;

import com.rescuelink.entity.EmergencyReport;
import com.rescuelink.entity.EmergencyType;
import com.rescuelink.entity.ReportStatus;
import java.time.Instant;

/**
 * Public-safe view returned by GET /reports/track/{token}. It intentionally
 * omits the reporter's phone number and internal id so the tracking link can be
 * opened by the anonymous reporter without exposing private details.
 */
public record ReportTrackingResponse(
        String reference,
        ReportStatus status,
        EmergencyType emergencyType,
        String locationText,
        Instant reportedAt,
        Instant updatedAt
) {
    public static ReportTrackingResponse fromEntity(EmergencyReport entity) {
        return new ReportTrackingResponse(
                "RPT-" + String.format("%04d", entity.getId()),
                entity.getStatus(),
                entity.getEmergencyType(),
                entity.getLocationText(),
                entity.getReportedAt(),
                entity.getUpdatedAt()
        );
    }
}
