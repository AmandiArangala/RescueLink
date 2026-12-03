package com.rescuelink.concurrency;

import com.rescuelink.dto.AssignmentDtos.AssignmentResponse;
import com.rescuelink.entity.Assignment;
import com.rescuelink.entity.Assignment.AssignmentStatus;
import com.rescuelink.repository.AssignmentRepository;
import com.rescuelink.service.AssignmentService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The per-assignment response timer on the ScheduledExecutorService. */
@ExtendWith(MockitoExtension.class)
class AssignmentTimeoutSchedulerTests {

    @Mock
    private AssignmentService assignmentService;
    @Mock
    private AssignmentRepository assignments;

    private DispatchExecutors executors;
    private AssignmentTimeoutScheduler scheduler;

    @BeforeEach
    void setUp() {
        executors = new DispatchExecutors(2);
        scheduler = new AssignmentTimeoutScheduler(executors, assignmentService, assignments);
    }

    @AfterEach
    void tearDown() throws InterruptedException {
        executors.shutdown();
    }

    private static AssignmentResponse timedOut() {
        AssignmentResponse response = mock(AssignmentResponse.class);
        when(response.status()).thenReturn("TIMED_OUT");
        return response;
    }

    @Test
    void releasesAsTimedOutWhenTheDeadlinePasses() {
        AssignmentResponse response = timedOut();
        when(assignmentService.release(7L, AssignmentStatus.TIMED_OUT)).thenReturn(response);

        scheduler.schedule(7L, Instant.now().plusMillis(100));

        verify(assignmentService, timeout(2000)).release(7L, AssignmentStatus.TIMED_OUT);
        assertEquals(0, scheduler.pendingTimers());
    }

    @Test
    void doesNotFireBeforeTheDeadline() {
        scheduler.schedule(7L, Instant.now().plusSeconds(30));

        verify(assignmentService, after(300).never()).release(any(), any());
        assertEquals(1, scheduler.pendingTimers());
    }

    @Test
    void cancelledTimerNeverFires() {
        scheduler.schedule(7L, Instant.now().plusMillis(150));
        scheduler.cancel(7L);

        verify(assignmentService, after(500).never()).release(any(), any());
    }

    @Test
    void startupReArmsTimersForWaitingAssignments() {
        Assignment overdue = new Assignment();
        overdue.setId(9L);
        overdue.setResponseDeadline(Instant.now().minusSeconds(5));
        when(assignments.findByStatus(AssignmentStatus.AWAITING_RESPONSE)).thenReturn(List.of(overdue));
        AssignmentResponse response = timedOut();
        when(assignmentService.release(9L, AssignmentStatus.TIMED_OUT)).thenReturn(response);

        scheduler.recoverPendingTimeouts();

        verify(assignmentService, timeout(2000)).release(9L, AssignmentStatus.TIMED_OUT);
    }

    @Test
    void aFailingReleaseDoesNotKillTheTimerThreads() {
        when(assignmentService.release(1L, AssignmentStatus.TIMED_OUT))
                .thenThrow(new IllegalStateException("database down"));
        AssignmentResponse response = timedOut();
        when(assignmentService.release(2L, AssignmentStatus.TIMED_OUT)).thenReturn(response);

        scheduler.schedule(1L, Instant.now().plusMillis(50));
        scheduler.schedule(2L, Instant.now().plusMillis(100));

        verify(assignmentService, timeout(2000)).release(2L, AssignmentStatus.TIMED_OUT);
        verify(assignmentService, never()).release(3L, AssignmentStatus.TIMED_OUT);
    }
}
