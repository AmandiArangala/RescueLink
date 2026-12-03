package com.rescuelink.event;

/**
 * Application event published when an ambulance simulator confirms an operator action or status change via TCP CONFIRM.
 * Consumed by Member 3's operator service to transition assignment/ambulance state in the database.
 */
public record ActionConfirmedEvent(String actionId, String status, Long assignmentId, String ambulanceId) {
}
