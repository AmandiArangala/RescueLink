package com.rescuelink.service;

import com.rescuelink.entity.Assignment;
import com.rescuelink.entity.Assignment.AssignmentStatus;
import com.rescuelink.repository.AssignmentRepository;
import com.rescuelink.service.AssignmentExceptions.ConflictException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AssignmentTimeoutJobTest {

    @Mock
    private AssignmentRepository assignments;
    @Mock
    private AssignmentService assignmentService;

    private static Assignment withId(long id) {
        Assignment assignment = new Assignment();
        assignment.setId(id);
        return assignment;
    }

    @Test
    void releasesEveryExpiredAssignmentAsTimedOut() {
        when(assignments.findByStatusAndResponseDeadlineBefore(
                eq(AssignmentStatus.AWAITING_RESPONSE), any(Instant.class)))
                .thenReturn(List.of(withId(1L), withId(2L)));

        new AssignmentTimeoutJob(assignments, assignmentService).releaseExpired();

        verify(assignmentService).release(1L, AssignmentStatus.TIMED_OUT);
        verify(assignmentService).release(2L, AssignmentStatus.TIMED_OUT);
    }

    @Test
    void oneFailureDoesNotStopTheRest() {
        when(assignments.findByStatusAndResponseDeadlineBefore(
                eq(AssignmentStatus.AWAITING_RESPONSE), any(Instant.class)))
                .thenReturn(List.of(withId(1L), withId(2L)));
        when(assignmentService.release(1L, AssignmentStatus.TIMED_OUT))
                .thenThrow(new ConflictException("RESPONSE_WINDOW_OPEN", "clock skew"));

        new AssignmentTimeoutJob(assignments, assignmentService).releaseExpired();

        verify(assignmentService).release(2L, AssignmentStatus.TIMED_OUT);
    }
}
