package com.rescuelink.dto;

import com.rescuelink.entity.EmergencyType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Request payload for POST /api/reports.
 * Matches docs/api-contract.md (Section 2).
 */
public record CreateReportRequest(
        @NotNull(message = "Emergency type is required")
        EmergencyType emergencyType,

        @NotBlank(message = "Location is required")
        @Size(min = 3, max = 255, message = "Location must be between 3 and 255 characters")
        String locationText,

        @Size(max = 500, message = "Description must not exceed 500 characters")
        String description,

        @NotBlank(message = "Reporter phone number is required")
        @Pattern(
                regexp = "^(\\+?\\d{1,4}[\\s-]?)?\\(?\\d{2,4}\\)?[\\s.-]?\\d{3,4}[\\s.-]?\\d{3,4}$",
                message = "Invalid phone number format. Please provide a valid telephone number (e.g. +94771234567 or 0771234567)"
        )
        String reporterPhone
) {
}
