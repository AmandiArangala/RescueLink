package com.rescuelink.service;

import com.rescuelink.dto.AssignmentDtos.AssignmentResponse;
import com.rescuelink.dto.AssignmentDtos.CreateAssignmentRequest;
import com.rescuelink.entity.Assignment.AssignmentStatus;

import java.util.List;

/**
 * Member 2 - secure dispatch use cases (api-contract section 3).
 */
public interface AssignmentService {

    /**
     * Reserve a reachable {@code AT_HOSPITAL} ambulance for a {@code PENDING}
     * report and schedule TLS delivery to the simulator.
     */
    /** Reserve an ambulance; {@code assignedBy} is the dispatcher's username, kept for the audit trail. */
    AssignmentResponse create(CreateAssignmentRequest request, String assignedBy);

    default AssignmentResponse create(CreateAssignmentRequest request) {
        return create(request, null);
    }

    /** List assignments, optionally restricted to active ones. */
    List<AssignmentResponse> list(boolean activeOnly);

    /** View a single assignment, or 404 if it does not exist. */
    AssignmentResponse get(Long id);

    /** Assignment history for one report, newest first. */
    List<AssignmentResponse> historyForReport(Long reportId);

    /**
     * Release a reservation whose operator declined or whose response
     * window elapsed (api-contract section 8, step 7). In one transaction the
     * assignment becomes {@code outcome} ({@code DECLINED} or {@code TIMED_OUT}),
     * the report returns to {@code PENDING} and the ambulance returns to
     * {@code AT_HOSPITAL}. Called by Member 3 (operator decline) and Member 5
     * (timeout job). Repeating it for an already-settled assignment is a no-op.
     */
    AssignmentResponse release(Long assignmentId, AssignmentStatus outcome);

    /**
     * Apply an operator accept that the simulator confirmed: the assignment
     * becomes {@code ACCEPTED}, the ambulance {@code ON_EMERGENCY} and the
     * report {@code IN_PROGRESS}. Uses the same conditional claim as
     * {@link #release}, so an accept that loses a race with a decline or
     * timeout changes nothing. Returns whether this call won.
     */
    boolean accept(Long assignmentId);
}
