package com.rescuelink.event;

import com.rescuelink.dto.EmergencyReportResponse;

/**
 * Domain event published when an emergency report status changes (e.g. RESOLVED, CANCELLED).
 * Consumed by Member 5's SSE event hub to emit "report.updated" SSE events to dispatchers.
 */
public record ReportUpdatedEvent(EmergencyReportResponse report) {
}
