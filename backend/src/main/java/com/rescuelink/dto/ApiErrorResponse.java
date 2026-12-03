package com.rescuelink.dto;

import java.time.Instant;
import java.util.Collections;
import java.util.List;

/**
 * Standard error response envelope matching docs/api-contract.md (Section 11).
 * <pre>
 * {
 *   "error": "INVALID_STATE",
 *   "message": "...",
 *   "details": [],
 *   "timestamp": "2026-11-16T10:00:00Z"
 * }
 * </pre>
 */
public record ApiErrorResponse(
        String error,
        String message,
        List<String> details,
        Instant timestamp
) {
    public static ApiErrorResponse of(String error, String message) {
        return new ApiErrorResponse(error, message, Collections.emptyList(), Instant.now());
    }

    public static ApiErrorResponse of(String error, String message, List<String> details) {
        return new ApiErrorResponse(error, message, details != null ? details : Collections.emptyList(), Instant.now());
    }
}
