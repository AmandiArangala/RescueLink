package com.rescuelink.concurrency;

import com.rescuelink.entity.Assignment;
import com.rescuelink.entity.Assignment.AssignmentStatus;
import com.rescuelink.event.AssignmentReservedEvent;
import com.rescuelink.repository.AssignmentRepository;
import com.rescuelink.service.DispatchEventPublisher;
import com.rescuelink.tls.AssignmentDeliveryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

/**
 * Member 5 - concurrent TLS delivery jobs with retry (api-contract section 7).
 *
 * <p>Each new assignment becomes its own delivery job on the worker pool, so
 * several dispatchers assigning at once never wait on each other or on the
 * HTTP request thread. A failed attempt is retried with growing back-off
 * (2 s, 4 s, ...) up to {@code rescuelink.jobs.delivery-max-attempts}, but only
 * while the assignment is still {@code AWAITING_RESPONSE} and inside its
 * response window. After the last failure a {@code DELIVERY_FAILED} alert is
 * raised; the response timeout then frees the ambulance.</p>
 */
@Service
public class AssignmentDeliveryJobs {

    private static final Logger log = LoggerFactory.getLogger(AssignmentDeliveryJobs.class);

    private final DispatchExecutors executors;
    private final AssignmentDeliveryService delivery;
    private final AssignmentRepository assignments;
    private final DispatchEventPublisher events;
    private final int maxAttempts;
    private final long retryDelayMillis;

    public AssignmentDeliveryJobs(DispatchExecutors executors,
                                  AssignmentDeliveryService delivery,
                                  AssignmentRepository assignments,
                                  DispatchEventPublisher events,
                                  @Value("${rescuelink.jobs.delivery-max-attempts:3}") int maxAttempts,
                                  @Value("${rescuelink.jobs.delivery-retry-delay-ms:2000}") long retryDelayMillis) {
        this.executors = executors;
        this.delivery = delivery;
        this.assignments = assignments;
        this.events = events;
        this.maxAttempts = Math.max(1, maxAttempts);
        this.retryDelayMillis = Math.max(0, retryDelayMillis);
    }

    @EventListener
    public void onAssignmentReserved(AssignmentReservedEvent event) {
        submit(event.assignment());
    }

    /**
     * Start delivering {@code assignment} in the background.
     *
     * @return completes with {@code true} once delivered, {@code false} if every
     *         attempt failed or the assignment stopped waiting for a response
     */
    public CompletableFuture<Boolean> submit(Assignment assignment) {
        CompletableFuture<Boolean> outcome = new CompletableFuture<>();
        runAttempt(assignment, 1, outcome);
        return outcome;
    }

    private void runAttempt(Assignment assignment, int attempt, CompletableFuture<Boolean> outcome) {
        try {
            executors.workers().execute(() -> attempt(assignment, attempt, outcome));
        } catch (RejectedExecutionException shuttingDown) {
            outcome.complete(false);
        }
    }

    private void attempt(Assignment assignment, int attempt, CompletableFuture<Boolean> outcome) {
        Long id = assignment.getId();
        boolean delivered;
        try {
            delivered = delivery.attemptDelivery(assignment);
        } catch (RuntimeException exception) {
            log.warn("Delivery attempt {} for assignment {} threw: {}", attempt, id, exception.getMessage());
            delivered = false;
        }
        if (delivered) {
            outcome.complete(true);
            return;
        }

        if (!stillWaiting(assignment)) {
            log.info("Assignment {} no longer awaiting a response; delivery retries stopped", id);
            outcome.complete(false);
            return;
        }
        if (attempt >= maxAttempts) {
            events.publishAlert("DELIVERY_FAILED", "Assignment " + id + " could not be delivered to "
                    + assignment.getAmbulance().getId() + " over TLS after " + attempt + " attempts");
            outcome.complete(false);
            return;
        }

        long delay = retryDelayMillis * attempt; // 2 s, 4 s, ...
        log.info("Delivery attempt {} for assignment {} failed; retrying in {} ms", attempt, id, delay);
        try {
            executors.timers().schedule(() -> runAttempt(assignment, attempt + 1, outcome),
                    delay, TimeUnit.MILLISECONDS);
        } catch (RejectedExecutionException shuttingDown) {
            outcome.complete(false);
        }
    }

    /** Retry only while the operator could still answer. */
    private boolean stillWaiting(Assignment assignment) {
        Instant deadline = assignment.getResponseDeadline();
        if (deadline != null && Instant.now().isAfter(deadline)) {
            return false;
        }
        return assignments.findById(assignment.getId())
                .map(current -> current.getStatus() == AssignmentStatus.AWAITING_RESPONSE)
                .orElse(false);
    }
}
