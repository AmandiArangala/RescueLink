package com.rescuelink.event;

import com.rescuelink.entity.Assignment;

/**
 * Raised after a new assignment's reservation transaction commits. Member 5's
 * dispatch jobs react to it: concurrent TLS delivery and the response-deadline
 * timer.
 */
public record AssignmentReservedEvent(Assignment assignment) {
}
