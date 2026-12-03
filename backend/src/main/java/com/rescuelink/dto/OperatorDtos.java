package com.rescuelink.dto;

import com.rescuelink.entity.Ambulance;
import com.rescuelink.entity.Assignment;
import com.rescuelink.entity.EmergencyReport;
import com.rescuelink.entity.EmergencyType;
import com.rescuelink.entity.ReportStatus;

import java.time.Instant;

public final class OperatorDtos {
    private OperatorDtos() {}

    public record DecisionRequest(Long assignmentId, String decision) {}
    public record StatusRequest(String action) {}
    public record ActionResponse(String actionId, String status) {}

    public record AmbulanceResponse(
            String id, String vehicleNumber, String displayName,
            Ambulance.AmbulanceStatus status, boolean reachable,
            Instant lastHeartbeatAt, Instant updatedAt) {
        public static AmbulanceResponse from(Ambulance ambulance) {
            return new AmbulanceResponse(ambulance.getId(), ambulance.getVehicleNumber(),
                    ambulance.getDisplayName(), ambulance.getStatus(), ambulance.isReachable(),
                    ambulance.getLastHeartbeatAt(), ambulance.getUpdatedAt());
        }
    }

    public record AssignmentResponse(
            Long id, Assignment.AssignmentStatus status, Instant assignedAt,
            Instant responseDeadline, Instant respondedAt) {
        public static AssignmentResponse from(Assignment assignment) {
            return new AssignmentResponse(assignment.getId(), assignment.getStatus(),
                    assignment.getAssignedAt(), assignment.getResponseDeadline(),
                    assignment.getRespondedAt());
        }
    }

    public record ReportResponse(
            Long id, EmergencyType emergencyType, String locationText,
            String description, String reporterPhone, ReportStatus status,
            Instant reportedAt) {
        public static ReportResponse from(EmergencyReport report) {
            return new ReportResponse(report.getId(), report.getEmergencyType(),
                    report.getLocationText(), report.getDescription(), report.getReporterPhone(),
                    report.getStatus(), report.getReportedAt());
        }
    }

    public record CurrentResponse(
            AmbulanceResponse ambulance,
            AssignmentResponse assignment,
            ReportResponse report) {}

    public record ErrorResponse(
            String error, String message, java.util.List<String> details, Instant timestamp) {}
}
