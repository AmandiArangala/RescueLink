package com.rescuelink.service;

import com.rescuelink.entity.Assignment;
import com.rescuelink.entity.Assignment.AssignmentStatus;
import com.rescuelink.repository.AssignmentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

/**
 * Releases assignments whose operator did not answer within the response
 * window (api-contract section 8, step 7). Each expired assignment is released
 * in its own transaction via {@link AssignmentService#release}, which is
 * idempotent, so overlapping runs or a racing decline/accept are safe.
 */
@Component
public class AssignmentTimeoutJob {

    private static final Logger log = LoggerFactory.getLogger(AssignmentTimeoutJob.class);

    private final AssignmentRepository assignments;
    private final AssignmentService assignmentService;

    public AssignmentTimeoutJob(AssignmentRepository assignments, AssignmentService assignmentService) {
        this.assignments = assignments;
        this.assignmentService = assignmentService;
    }

    @Scheduled(fixedDelayString = "${rescuelink.assignment.timeout-check-ms:2000}")
    public void releaseExpired() {
        List<Assignment> expired = assignments.findByStatusAndResponseDeadlineBefore(
                AssignmentStatus.AWAITING_RESPONSE, Instant.now());
        for (Assignment assignment : expired) {
            try {
                assignmentService.release(assignment.getId(), AssignmentStatus.TIMED_OUT);
                log.info("Assignment [{}] timed out; reservation released", assignment.getId());
            } catch (RuntimeException exception) {
                log.warn("Could not time out assignment [{}]: {}",
                        assignment.getId(), exception.getMessage());
            }
        }
    }
}
