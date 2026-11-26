package com.rescuelink.service;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

/**
 * Member 5 - live updates over Server-Sent Events (api-contract section 6).
 *
 * <p>Dispatchers receive every event; an operator receives only events for
 * their own ambulance. Two executors keep this off the business threads:</p>
 * <ul>
 *   <li>a single-thread {@link ExecutorService} sends every event, so callers
 *       never block on a slow browser and events arrive in publish order;</li>
 *   <li>a {@link ScheduledExecutorService} sends a keep-alive comment every
 *       {@code rescuelink.sse.keep-alive-seconds} (15 s) so proxies keep idle
 *       streams open and dead clients are detected and dropped.</li>
 * </ul>
 */
@Service
public class SseEventHub {

    public static final String DISPATCHER = "DISPATCHER";
    public static final String OPERATOR = "OPERATOR";

    private static final Logger log = LoggerFactory.getLogger(SseEventHub.class);
    /** Browser retry delay after a dropped stream. */
    private static final long RECONNECT_MILLIS = 3_000;

    private final List<Subscriber> subscribers = new CopyOnWriteArrayList<>();
    private final ExecutorService sender;
    private final ScheduledExecutorService keepAlive;
    private final long keepAliveSeconds;

    @Autowired
    public SseEventHub(@Value("${rescuelink.sse.keep-alive-seconds:15}") long keepAliveSeconds) {
        this(keepAliveSeconds, Executors.newSingleThreadExecutor(daemon("sse-sender")));
    }

    /** For tests: supply the executor that sends events (e.g. a direct one). */
    SseEventHub(long keepAliveSeconds, ExecutorService sender) {
        this.keepAliveSeconds = keepAliveSeconds;
        this.sender = sender;
        this.keepAlive = Executors.newSingleThreadScheduledExecutor(daemon("sse-keep-alive"));
    }

    @PostConstruct
    void startKeepAlive() {
        if (keepAliveSeconds > 0) {
            keepAlive.scheduleAtFixedRate(this::sendKeepAlive,
                    keepAliveSeconds, keepAliveSeconds, TimeUnit.SECONDS);
        }
    }

    @PreDestroy
    void stop() {
        keepAlive.shutdownNow();
        sender.shutdown();
        subscribers.forEach(subscriber -> subscriber.emitter().complete());
        subscribers.clear();
    }

    /**
     * Open a stream. The role and ambulance were already checked against the
     * caller's login by {@code OperatorController.events}.
     */
    public SseEmitter subscribe(String role, String ambulanceId) {
        SseEmitter emitter = newEmitter();
        Subscriber subscriber = new Subscriber(role, ambulanceId, emitter);
        subscribers.add(subscriber);
        emitter.onCompletion(() -> subscribers.remove(subscriber));
        emitter.onTimeout(() -> subscribers.remove(subscriber));
        emitter.onError(error -> subscribers.remove(subscriber));
        // Flush the response headers right away so EventSource.onopen fires
        // (and tell the browser how fast to reconnect).
        send(subscriber, SseEmitter.event().comment("connected").reconnectTime(RECONNECT_MILLIS));
        log.debug("SSE subscribed role={} ambulance={} (open streams: {})",
                role, ambulanceId, subscribers.size());
        return emitter;
    }

    /** Send to every dispatcher. */
    public void toDispatchers(String eventName, Object data) {
        broadcast(Subscriber::isDispatcher, eventName, data);
    }

    /** Send to the operator(s) signed in for {@code ambulanceId}. */
    public void toOperator(String ambulanceId, String eventName, Object data) {
        broadcast(subscriber -> subscriber.isOperatorFor(ambulanceId), eventName, data);
    }

    /** Send to every dispatcher and to the operator of {@code ambulanceId}. */
    public void toDispatchersAndOperator(String ambulanceId, String eventName, Object data) {
        broadcast(subscriber -> subscriber.isDispatcher() || subscriber.isOperatorFor(ambulanceId),
                eventName, data);
    }

    /**
     * Original entry point used by the operator flow: {@code DISPATCHER} goes to
     * dispatchers; {@code OPERATOR} goes to that ambulance's operator, or to all
     * operators when {@code ambulanceId} is null.
     */
    public void publish(String role, String ambulanceId, String eventName, Object data) {
        if (DISPATCHER.equals(role)) {
            toDispatchers(eventName, data);
        } else if (ambulanceId == null) {
            broadcast(Subscriber::isOperator, eventName, data);
        } else {
            toOperator(ambulanceId, eventName, data);
        }
    }

    /** Number of open streams (for logs and tests). */
    public int openStreams() {
        return subscribers.size();
    }

    /** Overridable so tests can capture what is sent. */
    SseEmitter newEmitter() {
        return new SseEmitter(0L); // no server-side timeout; keep-alive detects dead clients
    }

    private void broadcast(Predicate<Subscriber> audience, String eventName, Object data) {
        try {
            sender.execute(() -> {
                for (Subscriber subscriber : subscribers) {
                    if (audience.test(subscriber)) {
                        send(subscriber, SseEmitter.event()
                                .name(eventName)
                                .data(data, MediaType.APPLICATION_JSON));
                    }
                }
            });
        } catch (RejectedExecutionException shuttingDown) {
            log.debug("SSE event {} dropped: hub is shutting down", eventName);
        }
    }

    private void sendKeepAlive() {
        try {
            sender.execute(() -> subscribers.forEach(subscriber ->
                    send(subscriber, SseEmitter.event().comment("keep-alive"))));
        } catch (RejectedExecutionException shuttingDown) {
            // stopping
        }
    }

    private void send(Subscriber subscriber, SseEmitter.SseEventBuilder event) {
        try {
            // SseEmitter is not safe for concurrent sends to the same stream.
            synchronized (subscriber) {
                subscriber.emitter().send(event);
            }
        } catch (IOException | IllegalStateException closed) {
            // The browser went away; forget the stream.
            subscribers.remove(subscriber);
            log.debug("SSE stream closed role={} ambulance={}", subscriber.role(), subscriber.ambulanceId());
        }
    }

    private static java.util.concurrent.ThreadFactory daemon(String name) {
        return runnable -> {
            Thread thread = new Thread(runnable, name);
            thread.setDaemon(true);
            return thread;
        };
    }

    private record Subscriber(String role, String ambulanceId, SseEmitter emitter) {
        boolean isDispatcher() {
            return DISPATCHER.equals(role);
        }

        boolean isOperator() {
            return OPERATOR.equals(role);
        }

        boolean isOperatorFor(String id) {
            return isOperator() && id != null && id.equals(ambulanceId);
        }
    }
}
