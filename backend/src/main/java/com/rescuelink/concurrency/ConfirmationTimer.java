package com.rescuelink.concurrency;

import com.fasterxml.jackson.databind.JsonNode;
import com.rescuelink.tcpserver.TcpControlServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Member 5 - the 5-second simulator confirmation timer (api-contract section 4:
 * "No confirmation within 5 seconds means no status change").
 *
 * <p>For each operator command, exactly one of two things happens:</p>
 * <ul>
 *   <li>the simulator's CONFIRM/REJECT arrives in time: the timer is cancelled
 *       and {@code onReply} runs on a worker thread (never on the NIO event
 *       loop that received the message);</li>
 *   <li>the window closes first: {@code onTimeout} runs, and a reply that
 *       arrives later is ignored.</li>
 * </ul>
 */
@Component
public class ConfirmationTimer {

    private static final Logger log = LoggerFactory.getLogger(ConfirmationTimer.class);

    private final DispatchExecutors executors;
    private final TcpControlServer tcpServer;
    private final long timeoutSeconds;
    private final Map<String, Pending> waiting = new ConcurrentHashMap<>();

    public ConfirmationTimer(DispatchExecutors executors, TcpControlServer tcpServer,
                             @Value("${rescuelink.simulator.confirmation-timeout-seconds:5}") long timeoutSeconds) {
        this.executors = executors;
        this.tcpServer = tcpServer;
        this.timeoutSeconds = timeoutSeconds;
    }

    public long timeoutSeconds() {
        return timeoutSeconds;
    }

    /**
     * Wait for the simulator's reply to {@code actionId}. Call before sending the
     * command, so a fast reply cannot be missed.
     */
    public void expect(String actionId, Consumer<JsonNode> onReply, Runnable onTimeout) {
        Pending pending = new Pending();
        waiting.put(actionId, pending);

        try {
            pending.timer = executors.timers().schedule(() -> {
                if (pending.settled.compareAndSet(false, true)) {
                    waiting.remove(actionId, pending);
                    tcpServer.removeConfirmation(actionId);
                    log.info("No simulator reply for action {} within {} s", actionId, timeoutSeconds);
                    runSafely(onTimeout, actionId);
                }
            }, timeoutSeconds, TimeUnit.SECONDS);
        } catch (RejectedExecutionException shuttingDown) {
            waiting.remove(actionId, pending);
            runSafely(onTimeout, actionId);
            return;
        }

        tcpServer.onConfirmation(actionId, message -> {
            if (!pending.settled.compareAndSet(false, true)) {
                log.info("Ignoring late simulator reply for action {}", actionId);
                return;
            }
            waiting.remove(actionId, pending);
            pending.timer.cancel(false);
            try {
                executors.workers().execute(() -> {
                    try {
                        onReply.accept(message);
                    } catch (RuntimeException exception) {
                        log.warn("Handling reply for action {} failed: {}", actionId, exception.getMessage());
                    }
                });
            } catch (RejectedExecutionException shuttingDown) {
                log.debug("Reply for action {} dropped: shutting down", actionId);
            }
        });
    }

    /**
     * Forget {@code actionId} without running either callback, e.g. when the
     * command could not be sent at all (the caller already reported that).
     */
    public void cancel(String actionId) {
        Pending pending = waiting.remove(actionId);
        if (pending != null && pending.settled.compareAndSet(false, true) && pending.timer != null) {
            pending.timer.cancel(false);
        }
        tcpServer.removeConfirmation(actionId);
    }

    /** Commands still waiting for a reply (for logs and tests). */
    public int waitingCount() {
        return waiting.size();
    }

    private static final class Pending {
        final AtomicBoolean settled = new AtomicBoolean(false);
        volatile ScheduledFuture<?> timer;
    }

    private static void runSafely(Runnable action, String actionId) {
        try {
            action.run();
        } catch (RuntimeException exception) {
            log.warn("Timeout handling for action {} failed: {}", actionId, exception.getMessage());
        }
    }
}
