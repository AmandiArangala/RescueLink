package com.rescuelink.concurrency;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rescuelink.tcpserver.TcpControlServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

/** Exactly one of "reply applied" or "timed out" happens for each command. */
@ExtendWith(MockitoExtension.class)
class ConfirmationTimerTests {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Mock
    private TcpControlServer tcpServer;

    private DispatchExecutors executors;

    @BeforeEach
    void setUp() {
        executors = new DispatchExecutors(2);
    }

    @AfterEach
    void tearDown() throws InterruptedException {
        executors.shutdown();
    }

    /** The handler ConfirmationTimer registered for {@code actionId}. */
    @SuppressWarnings("unchecked")
    private Consumer<JsonNode> replyHandler(String actionId) {
        ArgumentCaptor<Consumer<JsonNode>> handler = ArgumentCaptor.forClass(Consumer.class);
        verify(tcpServer).onConfirmation(eq(actionId), handler.capture());
        return handler.getValue();
    }

    @Test
    void replyInTimeRunsOnAWorkerAndCancelsTheTimeout() throws Exception {
        ConfirmationTimer timer = new ConfirmationTimer(executors, tcpServer, 1);
        CountDownLatch applied = new CountDownLatch(1);
        AtomicReference<String> appliedOn = new AtomicReference<>();
        AtomicInteger timeouts = new AtomicInteger();

        timer.expect("act-1", message -> {
            appliedOn.set(Thread.currentThread().getName());
            applied.countDown();
        }, timeouts::incrementAndGet);
        replyHandler("act-1").accept(JSON.readTree("{\"type\":\"CONFIRM\"}"));

        assertTrue(applied.await(2, TimeUnit.SECONDS));
        assertTrue(appliedOn.get().startsWith("dispatch-worker"), appliedOn.get());
        assertNotEquals("main", appliedOn.get());
        Thread.sleep(1300); // past the 1 s window
        assertEquals(0, timeouts.get());
        assertEquals(0, timer.waitingCount());
    }

    @Test
    void noReplyTimesOutAndALateReplyIsIgnored() throws Exception {
        ConfirmationTimer timer = new ConfirmationTimer(executors, tcpServer, 1);
        AtomicInteger replies = new AtomicInteger();
        CountDownLatch timedOut = new CountDownLatch(1);

        timer.expect("act-2", message -> replies.incrementAndGet(), timedOut::countDown);
        Consumer<JsonNode> handler = replyHandler("act-2");

        assertTrue(timedOut.await(3, TimeUnit.SECONDS));
        verify(tcpServer, timeout(1000)).removeConfirmation("act-2");

        handler.accept(JSON.readTree("{\"type\":\"CONFIRM\"}")); // too late
        Thread.sleep(200);
        assertEquals(0, replies.get());
    }

    @Test
    void cancelledCommandNeverTimesOut() throws Exception {
        ConfirmationTimer timer = new ConfirmationTimer(executors, tcpServer, 1);
        AtomicInteger timeouts = new AtomicInteger();

        timer.expect("act-3", message -> { }, timeouts::incrementAndGet);
        timer.cancel("act-3"); // e.g. the command could not be sent

        Thread.sleep(1400);
        assertEquals(0, timeouts.get());
        verify(tcpServer).removeConfirmation("act-3");
        verify(tcpServer).onConfirmation(eq("act-3"), any());
    }
}
