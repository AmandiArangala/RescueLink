package com.rescuelink.concurrency;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Member 5 - the thread pools behind dispatch jobs (api-contract section 7).
 *
 * <ul>
 *   <li><b>workers</b> - a bounded {@link ExecutorService} that runs the actual
 *       work: TLS delivery attempts, assignment timeouts, applying simulator
 *       confirmations. Its queue is bounded; when full, the submitting thread
 *       runs the task itself instead of dropping it.</li>
 *   <li><b>timers</b> - a {@link ScheduledExecutorService} that only decides
 *       <em>when</em> something happens (delivery retry backoff, the 2 min
 *       response deadline, the 5 s confirmation window) and hands the work to
 *       the workers, so a slow job never delays another timer.</li>
 * </ul>
 */
@Component
public class DispatchExecutors {

    private static final Logger log = LoggerFactory.getLogger(DispatchExecutors.class);
    private static final int QUEUE_CAPACITY = 100;

    private final ThreadPoolExecutor workers;
    private final ScheduledThreadPoolExecutor timers;

    public DispatchExecutors(@Value("${rescuelink.jobs.worker-threads:4}") int workerThreads) {
        int size = Math.max(1, workerThreads);
        this.workers = new ThreadPoolExecutor(size, size, 0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(QUEUE_CAPACITY), named("dispatch-worker"),
                new ThreadPoolExecutor.CallerRunsPolicy());
        this.timers = new ScheduledThreadPoolExecutor(2, named("dispatch-timer"));
        // Cancelled timers (e.g. an accepted assignment's deadline) are removed at once.
        this.timers.setRemoveOnCancelPolicy(true);
        log.info("Dispatch job pools ready: {} worker threads, 2 timer threads", size);
    }

    /** Runs dispatch work. */
    public ExecutorService workers() {
        return workers;
    }

    /** Schedules dispatch work for later. */
    public ScheduledExecutorService timers() {
        return timers;
    }

    @PreDestroy
    public void shutdown() throws InterruptedException {
        timers.shutdownNow();
        workers.shutdown();
        if (!workers.awaitTermination(5, TimeUnit.SECONDS)) {
            workers.shutdownNow();
        }
    }

    private static ThreadFactory named(String prefix) {
        AtomicInteger counter = new AtomicInteger();
        return runnable -> {
            Thread thread = new Thread(runnable, prefix + "-" + counter.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        };
    }
}
