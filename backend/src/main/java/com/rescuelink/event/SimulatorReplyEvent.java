package com.rescuelink.event;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Published for every CONFIRM or REJECT the simulator sends back for an
 * operator command, carrying the full message so the operator flow can read
 * fields such as {@code decision} or {@code action}.
 */
public record SimulatorReplyEvent(String actionId, String ambulanceId, JsonNode message) {
}
