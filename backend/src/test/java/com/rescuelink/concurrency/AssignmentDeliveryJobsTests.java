package com.rescuelink.concurrency;

import com.rescuelink.entity.Ambulance;
import com.rescuelink.entity.Assignment;
import com.rescuelink.entity.Assignment.AssignmentStatus;
import com.rescuelink.repository.AssignmentRepository;
import com.rescuelink.service.DispatchEventPublisher;
import com.rescuelink.tls.AssignmentDeliveryService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Delivery retries, giving up, and stopping when the assignment settles. */
@ExtendWith(MockitoExtension.class)
class AssignmentDeliveryJobsTests {

    @Mock
    private AssignmentDeliveryService delivery;
    @Mock
    private AssignmentRepository assignments;
    @Mock
    private DispatchEventPublisher events;

    private DispatchExecutors executors;
    private AssignmentDeliveryJobs jobs;
    private Assignment assignment;

    @BeforeEach
    void setUp() {
        executors = new DispatchExecutors(2);
        // 3 attempts, 10 ms base back-off so the test is fast.
        jobs = new AssignmentDeliveryJobs(executors, delivery, assignments, events, 3, 10);

        assignment = new Assignment();
        assignment.setId(7L);
        assignment.setAmbulance(new Ambulance("AMB-02", "Ambulance unit 2"));
        assignment.setStatus(AssignmentStatus.AWAITING_RESPONSE);
        assignment.setResponseDeadline(Instant.now().plusSeconds(30));
        lenient().when(assignments.findById(7L)).thenReturn(Optional.of(assignment));
    }

    @AfterEach
    void tearDown() throws InterruptedException {
        executors.shutdown();
    }

    @Test
    void firstAttemptSucceedsWithoutRetry() throws Exception {
        when(delivery.attemptDelivery(assignment)).thenReturn(true);

        assertTrue(jobs.submit(assignment).get(2, TimeUnit.SECONDS));
        verify(delivery, times(1)).attemptDelivery(assignment);
        verify(events, never()).publishAlert(any(), any());
    }

    @Test
    void retriesUntilDelivered() throws Exception {
        when(delivery.attemptDelivery(assignment)).thenReturn(false, false, true);

        assertTrue(jobs.submit(assignment).get(2, TimeUnit.SECONDS));
        verify(delivery, times(3)).attemptDelivery(assignment);
        verify(events, never()).publishAlert(any(), any());
    }

    @Test
    void givesUpAfterMaxAttemptsAndAlertsOnce() throws Exception {
        when(delivery.attemptDelivery(assignment)).thenReturn(false);

        assertFalse(jobs.submit(assignment).get(2, TimeUnit.SECONDS));
        verify(delivery, times(3)).attemptDelivery(assignment);
        verify(events, times(1)).publishAlert(eq("DELIVERY_FAILED"), contains("after 3 attempts"));
    }

    @Test
    void stopsRetryingOnceTheAssignmentIsNoLongerWaiting() throws Exception {
        when(delivery.attemptDelivery(assignment)).thenReturn(false);
        Assignment declined = new Assignment();
        declined.setId(7L);
        declined.setStatus(AssignmentStatus.DECLINED);
        when(assignments.findById(7L)).thenReturn(Optional.of(declined));

        assertFalse(jobs.submit(assignment).get(2, TimeUnit.SECONDS));
        verify(delivery, times(1)).attemptDelivery(assignment);
        verify(events, never()).publishAlert(any(), any());
    }

    @Test
    void manyAssignmentsAreDeliveredConcurrently() throws Exception {
        // Each attempt takes 200 ms; with 2 workers, 4 deliveries take ~400 ms, not 800 ms.
        when(delivery.attemptDelivery(any())).thenAnswer(invocation -> {
            Thread.sleep(200);
            return true;
        });
        long start = System.nanoTime();
        var futures = java.util.stream.IntStream.range(0, 4).mapToObj(i -> jobs.submit(assignment)).toList();
        for (var future : futures) {
            assertTrue(future.get(3, TimeUnit.SECONDS));
        }
        long elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
        assertTrue(elapsedMillis < 750, "took " + elapsedMillis + " ms");
    }
}
