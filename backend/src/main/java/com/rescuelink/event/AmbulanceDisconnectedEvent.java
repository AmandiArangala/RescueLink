package com.rescuelink.event;

/**
 * Application event published when an ambulance simulator disconnects from the TCP server.
 * Consumed by fleet monitoring (Member 4) and live SSE hub (Member 5).
 */
public record AmbulanceDisconnectedEvent(String ambulanceId) {
}
