package com.rescuelink.event;

/**
 * Application event published when an ambulance simulator acknowledges delivery of an assignment via TCP DELIVERED.
 * Consumed by Member 2's secure dispatch module.
 */
public record AssignmentDeliveredEvent(Long assignmentId, String ambulanceId) {
}
