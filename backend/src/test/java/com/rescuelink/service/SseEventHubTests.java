package com.rescuelink.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Routing rules of the SSE hub: who receives which event. */
class SseEventHubTests {

    /** Records the SSE text written to each stream instead of a real response. */
    private static final class CapturingEmitter extends SseEmitter {
        final List<String> frames = new ArrayList<>();
        boolean broken;

        @Override
        public void send(SseEventBuilder builder) throws IOException {
            if (broken) {
                throw new IOException("client went away");
            }
            StringBuilder frame = new StringBuilder();
            builder.build().forEach(part -> frame.append(part.getData()));
            frames.add(frame.toString());
        }

        List<String> eventNames() {
            List<String> names = new ArrayList<>();
            for (String frame : frames) {
                for (String line : frame.split("\n")) {
                    if (line.startsWith("event:")) {
                        names.add(line.substring("event:".length()));
                    }
                }
            }
            return names;
        }
    }

    /** Runs tasks on the calling thread so tests need no waiting. */
    private static final class DirectExecutor extends AbstractExecutorService {
        private boolean shutdown;

        @Override public void execute(Runnable command) { command.run(); }
        @Override public void shutdown() { shutdown = true; }
        @Override public List<Runnable> shutdownNow() { shutdown = true; return List.of(); }
        @Override public boolean isShutdown() { return shutdown; }
        @Override public boolean isTerminated() { return shutdown; }
        @Override public boolean awaitTermination(long timeout, TimeUnit unit) { return true; }
    }

    private final Map<String, CapturingEmitter> streams = new HashMap<>();
    private SseEventHub hub;

    @BeforeEach
    void setUp() {
        hub = new SseEventHub(0, new DirectExecutor()) {
            @Override
            SseEmitter newEmitter() {
                return new CapturingEmitter();
            }
        };
        streams.put("dispatcher", (CapturingEmitter) hub.subscribe(SseEventHub.DISPATCHER, null));
        streams.put("amb01", (CapturingEmitter) hub.subscribe(SseEventHub.OPERATOR, "AMB-01"));
        streams.put("amb02", (CapturingEmitter) hub.subscribe(SseEventHub.OPERATOR, "AMB-02"));
    }

    @AfterEach
    void tearDown() {
        hub.stop();
    }

    @Test
    void everyStreamGetsAnImmediateConnectedComment() {
        streams.values().forEach(stream ->
                assertTrue(stream.frames.get(0).contains(":connected"), stream.frames.toString()));
    }

    @Test
    void dispatcherEventsReachOnlyDispatchers() {
        hub.toDispatchers("report.created", Map.of("id", 1));

        assertEquals(List.of("report.created"), streams.get("dispatcher").eventNames());
        assertTrue(streams.get("amb01").eventNames().isEmpty());
        assertTrue(streams.get("amb02").eventNames().isEmpty());
    }

    @Test
    void ambulanceEventsReachDispatchersAndOnlyThatOperator() {
        hub.toDispatchersAndOperator("AMB-02", "assignment.updated", Map.of("id", 7));

        assertEquals(List.of("assignment.updated"), streams.get("dispatcher").eventNames());
        assertEquals(List.of("assignment.updated"), streams.get("amb02").eventNames());
        assertTrue(streams.get("amb01").eventNames().isEmpty());
    }

    @Test
    void legacyOperatorPublishStaysWithThatAmbulance() {
        hub.publish(SseEventHub.OPERATOR, "AMB-01", "alert", Map.of("error", "SIMULATOR_REJECTED"));

        assertEquals(List.of("alert"), streams.get("amb01").eventNames());
        assertTrue(streams.get("amb02").eventNames().isEmpty());
        assertTrue(streams.get("dispatcher").eventNames().isEmpty());
    }

    @Test
    void operatorWithoutAmbulanceIdReceivesNothingTargeted() {
        hub.toOperator(null, "assignment.updated", Map.of("id", 7));

        streams.values().forEach(stream -> assertTrue(stream.eventNames().isEmpty()));
    }

    @Test
    void brokenStreamIsDroppedAndOthersStillReceive() {
        streams.get("amb01").broken = true;

        hub.toDispatchersAndOperator("AMB-01", "ambulance.updated", Map.of("id", "AMB-01"));

        assertEquals(2, hub.openStreams());
        assertEquals(List.of("ambulance.updated"), streams.get("dispatcher").eventNames());
    }
}
