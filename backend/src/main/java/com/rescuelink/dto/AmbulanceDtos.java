package com.rescuelink.dto;

import com.rescuelink.entity.Ambulance;
import com.rescuelink.entity.Ambulance.AmbulanceStatus;
import com.rescuelink.entity.StatusHistory;

import java.time.Instant;

/**
 * Member 4 - REST response DTOs for ambulance fleet monitoring and status history.
 * Matches docs/api-contract.md (Section 5 & Section 10).
 */
public final class AmbulanceDtos {

    private AmbulanceDtos() {
    }

    public record AmbulanceResponse(
            String id,
            String vehicleNumber,
            String displayName,
            AmbulanceStatus status,
            boolean reachable,
            Instant lastHeartbeatAt,
            Instant updatedAt
    ) {
        public static AmbulanceResponse from(Ambulance ambulance) {
            return new AmbulanceResponse(
                    ambulance.getId(),
                    ambulance.getVehicleNumber(),
                    ambulance.getDisplayName(),
                    ambulance.getStatus(),
                    ambulance.isReachable(),
                    ambulance.getLastHeartbeatAt(),
                    ambulance.getUpdatedAt()
            );
        }
    }

    public record StatusHistoryResponse(
            Long id,
            String ambulanceId,
            Long assignmentId,
            AmbulanceStatus oldStatus,
            AmbulanceStatus newStatus,
            Instant changedAt
    ) {
        public static StatusHistoryResponse from(StatusHistory history) {
            return new StatusHistoryResponse(
                    history.getId(),
                    history.getAmbulance() != null ? history.getAmbulance().getId() : null,
                    history.getAssignment() != null ? history.getAssignment().getId() : null,
                    history.getOldStatus(),
                    history.getNewStatus(),
                    history.getChangedAt()
            );
        }
    }
}

