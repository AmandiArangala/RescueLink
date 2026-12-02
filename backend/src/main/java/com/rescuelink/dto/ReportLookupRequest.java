package com.rescuelink.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Public "find my report" request: the report reference (e.g. RPT-0071) plus
 * the phone number it was reported with. Both must match.
 */
public record ReportLookupRequest(
        @NotBlank(message = "Report reference is required")
        @Size(max = 20, message = "Report reference is too long")
        String reference,

        @NotBlank(message = "Phone number is required")
        @Size(max = 30, message = "Phone number is too long")
        String phone
) {
}
