package com.rescuelink.entity;

/**
 * Lifecycle statuses for an emergency report.
 * Matches docs/api-contract.md (Section 9).
 */
public enum ReportStatus {
    PENDING,
    ASSIGNED,
    IN_PROGRESS,
    RESOLVED,
    CANCELLED
}
