package com.rescuelink.dto;

import com.rescuelink.entity.Assignment;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;

/**
 * Member 2 - request/response payloads for the assignments API
 * (api-contract section 3). Grouped in one file to keep the assignment
 * contract in a single place and avoid clashing with other members' DTOs.
 */
public final class AssignmentDtos {

    private AssignmentDtos() {
    }

    /** POST /assignments body. */
    public record CreateAssignmentRequest(
            @NotNull(message = "reportId is required") Long reportId,
            @NotBlank(message = "ambulanceId is required") String ambulanceId) {
    }

    /** Assignment as returned by the API. */
    public record AssignmentResponse(
            Long id,
            Long reportId,
            String ambulanceId,
            String status,
            Instant assignedAt,
            Instant responseDeadline,
            Instant respondedAt,
            String assignedBy,
            ReportSummary report,
            AmbulanceSummary ambulance) {

        public static AssignmentResponse from(Assignment assignment) {
            var report = assignment.getReport();
            var ambulance = assignment.getAmbulance();
            return new AssignmentResponse(
                    assignment.getId(),
                    report != null ? report.getId() : null,
                    ambulance != null ? ambulance.getId() : null,
                    assignment.getStatus() != null ? assignment.getStatus().name() : null,
                    assignment.getAssignedAt(),
                    assignment.getResponseDeadline(),
                    assignment.getRespondedAt(),
                    assignment.getAssignedBy(),
                    report == null ? null : new ReportSummary(
                            report.getId(),
                            report.getEmergencyType() != null ? report.getEmergencyType().name() : null,
                            report.getLocationText(),
                            report.getStatus() != null ? report.getStatus().name() : null),
                    ambulance == null ? null : new AmbulanceSummary(
                            ambulance.getId(),
                            ambulance.getDisplayName(),
                            ambulance.getStatus() != null ? ambulance.getStatus().name() : null));
        }
    }

    public record ReportSummary(Long id, String emergencyType, String locationText, String status) {
    }

    public record AmbulanceSummary(String id, String displayName, String status) {
    }
}
