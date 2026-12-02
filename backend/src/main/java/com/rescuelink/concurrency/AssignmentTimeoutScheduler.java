package com.rescuelink.concurrency;

import com.rescuelink.entity.Assignment;
import com.rescuelink.entity.Assignment.AssignmentStatus;
import com.rescuelink.event.AssignmentReservedEvent;
import com.rescuelink.repository.AssignmentRepository;
import com.rescuelink.service.AssignmentExceptions.ConflictException;
import com.rescuelink.service.AssignmentService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Member 5 - the assignment response timer (2 min by default) (api-contract section 8,
 * step 7).
 *
 * <p>Every new assignment gets one timer on the {@link java.util.concurrent.ScheduledExecutorService}
 * that fires at its response deadline and releases it as {@code TIMED_OUT}
 * (report back to PENDING, ambulance back to AT_HOSPITAL). The release is
 * conditional, so a timer that fires after the operator already accepted or
 * declined changes nothing. On startup, timers are re-armed for assignments
 * that were still waiting when the backend stopped.</p>
 */
@Component
public class AssignmentTimeoutScheduler {

    private static final Logger log = LoggerFactory.getLogger(AssignmentTimeoutScheduler.class);
    /** Fire just after the deadline so the release's "deadline passed" check holds. */
    private static final Duration GRACE = Duration.ofMillis(250);
    private static final Duration RETRY_AFTER_EARLY_FIRE = Duration.ofSeconds(1);

    private final DispatchExecutors executors;
    private final AssignmentService assignmentService;
    private final AssignmentRepository assignments;
    private final Map<Long, ScheduledFuture<?>> pending = new ConcurrentHashMap<>();

    public AssignmentTimeoutScheduler(DispatchExecutors executors,
                                      AssignmentService assignmentService,
                                      AssignmentRepository assignments) {
        this.executors = executors;
        this.assignmentService = assignmentService;
        this.assignments = assignments;
    }

    @EventListener
    public void onAssignmentReserved(AssignmentReservedEvent event) {
        Assignment assignment = event.assignment();
        schedule(assignment.getId(), assignment.getResponseDeadline());
    }

    /**
     * Off in the test profile: a test context shares the team database and
     * must not time out assignments that belong to the running backend.
     */
    @Value("${rescuelink.jobs.recover-timeouts-on-startup:true}")
    private boolean recoverOnStartup = true;

    /** Re-arm timers for assignments still waiting from before a restart. */
    @EventListener(ApplicationReadyEvent.class)
    public void recoverPendingTimeouts() {
        if (!recoverOnStartup) {
            log.info("Startup timeout recovery disabled (rescuelink.jobs.recover-timeouts-on-startup=false)");
            return;
        }
        List<Assignment> waiting = assignments.findByStatus(AssignmentStatus.AWAITING_RESPONSE);
        waiting.forEach(assignment -> schedule(assignment.getId(), assignment.getResponseDeadline()));
        if (!waiting.isEmpty()) {
            log.info("Re-armed response timers for {} waiting assignment(s)", waiting.size());
        }
    }

    /** Release {@code assignmentId} as TIMED_OUT once {@code deadline} passes. */
    public void schedule(Long assignmentId, Instant deadline) {
        if (assignmentId == null || deadline == null) {
            return;
        }
        long delayMillis = Math.max(0, Duration.between(Instant.now(), deadline).plus(GRACE).toMillis());
        try {
            ScheduledFuture<?> timer = executors.timers().schedule(
                    () -> executors.workers().execute(() -> fire(assignmentId)),
                    delayMillis, TimeUnit.MILLISECONDS);
            ScheduledFuture<?> previous = pending.put(assignmentId, timer);
            if (previous != null) {
                previous.cancel(false);
            }
        } catch (RejectedExecutionException shuttingDown) {
            log.debug("Not scheduling timeout for assignment {}: shutting down", assignmentId);
        }
    }

    /** Stop the timer, e.g. when the assignment was settled some other way. */
    public void cancel(Long assignmentId) {
        ScheduledFuture<?> timer = pending.remove(assignmentId);
        if (timer != null) {
            timer.cancel(false);
        }
    }

    /** Number of armed timers (for logs and tests). */
    public int pendingTimers() {
        return pending.size();
    }

    private void fire(Long assignmentId) {
        pending.remove(assignmentId);
        try {
            String status = assignmentService.release(assignmentId, AssignmentStatus.TIMED_OUT).status();
            log.info("Response timer fired for assignment {}; status is now {}", assignmentId, status);
        } catch (ConflictException tooEarly) {
            // Clock skew between this host and the stored deadline: try again shortly.
            schedule(assignmentId, Instant.now().plus(RETRY_AFTER_EARLY_FIRE));
        } catch (RuntimeException exception) {
            log.warn("Could not time out assignment {}: {}", assignmentId, exception.getMessage());
        }
    }
}
