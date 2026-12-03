package com.rescuelink.dto;

import com.rescuelink.entity.EmergencyReport;
import com.rescuelink.entity.EmergencyType;
import com.rescuelink.entity.ReportStatus;
import java.time.Instant;

/**
 * Public-safe view returned by GET /reports/track/{token}. It intentionally
 * omits the reporter's phone number and internal id so the tracking link can be
 * opened by the anonymous reporter without exposing private details.
 *
 * <p>{@code stage} is what the reporter sees. It follows {@code status}, with
 * one extra step: once the crew has completed the mission the report is still
 * {@code IN_PROGRESS} until a dispatcher closes it, but the stage is already
 * {@code MISSION_COMPLETE}, so the tracking page never says "on the way" for a
 * crew that is already returning.</p>
 */
public record ReportTrackingResponse(
        String reference,
        ReportStatus status,
        String stage,
        EmergencyType emergencyType,
        String locationText,
        Instant reportedAt,
        Instant updatedAt
) {
    public static ReportTrackingResponse fromEntity(EmergencyReport entity) {
        return fromEntity(entity, false);
    }

    /** {@code missionComplete}: the report has an assignment the crew marked COMPLETED. */
    public static ReportTrackingResponse fromEntity(EmergencyReport entity, boolean missionComplete) {
        return new ReportTrackingResponse(
                "RPT-" + String.format("%04d", entity.getId()),
                entity.getStatus(),
                stageOf(entity.getStatus(), missionComplete),
                entity.getEmergencyType(),
                entity.getLocationText(),
                entity.getReportedAt(),
                entity.getUpdatedAt()
        );
    }

    static String stageOf(ReportStatus status, boolean missionComplete) {
        if (status == null) {
            return "RECEIVED";
        }
        return switch (status) {
            case PENDING -> "RECEIVED";
            case ASSIGNED -> "AMBULANCE_ASSIGNED";
            case IN_PROGRESS -> missionComplete ? "MISSION_COMPLETE" : "CREW_RESPONDING";
            case RESOLVED -> "RESOLVED";
            case CANCELLED -> "CANCELLED";
        };
    }
}
