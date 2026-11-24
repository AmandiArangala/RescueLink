package com.rescuelink.service;

import com.rescuelink.dto.AssignmentDtos.AssignmentResponse;
import com.rescuelink.dto.AssignmentDtos.CreateAssignmentRequest;

import java.util.List;

/**
 * Member 2 - secure dispatch use cases (api-contract section 3).
 */
public interface AssignmentService {

    /**
     * Reserve a reachable {@code AT_HOSPITAL} ambulance for a {@code PENDING}
     * report and schedule TLS delivery to the simulator.
     */
    AssignmentResponse create(CreateAssignmentRequest request);

    /** List assignments, optionally restricted to active ones. */
    List<AssignmentResponse> list(boolean activeOnly);

    /** View a single assignment, or 404 if it does not exist. */
    AssignmentResponse get(Long id);

    /** Assignment history for one report, newest first. */
    List<AssignmentResponse> historyForReport(Long reportId);
}
