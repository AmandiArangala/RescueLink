package com.rescuelink.dto;

import com.rescuelink.entity.EmergencyType;
import java.util.List;

/**
 * Predefined options returned by GET /api/reports/form-options.
 * Matches docs/api-contract.md (Section 2).
 */
public record FormOptionsResponse(
        List<EmergencyType> emergencyTypes,
        List<String> predefinedLocations
) {
}
