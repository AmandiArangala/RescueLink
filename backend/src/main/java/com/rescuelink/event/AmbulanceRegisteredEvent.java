package com.rescuelink.event;

/**
 * Application event published when an ambulance simulator registers its TCP connection on port 9001 via HELLO.
 */
public record AmbulanceRegisteredEvent(String ambulanceId) {
}
