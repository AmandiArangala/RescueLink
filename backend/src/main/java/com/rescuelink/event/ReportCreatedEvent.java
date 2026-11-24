package com.rescuelink.event;

import com.rescuelink.dto.EmergencyReportResponse;

/**
 * Domain event published when a new emergency report is created (status PENDING).
 * Consumed by Member 5's SSE event hub to emit "report.created" SSE events to dispatchers.
 */
public record ReportCreatedEvent(EmergencyReportResponse report) {
}
