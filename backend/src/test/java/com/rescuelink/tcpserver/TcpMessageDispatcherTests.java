package com.rescuelink.tcpserver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.channels.SocketChannel;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Unit tests for TcpMessageDispatcher routing by "type" property.
 */
@ExtendWith(MockitoExtension.class)
class TcpMessageDispatcherTests {

    private ObjectMapper objectMapper;
    private AmbulanceConnectionRegistry registry;
    private TestDispatcher dispatcher;

    @Mock
    private SocketChannel channel;

    private ConnectionAttachment attachment;

    static class TestDispatcher extends TcpMessageDispatcher {
        final AtomicInteger helloCount = new AtomicInteger();
        final AtomicInteger deliveredCount = new AtomicInteger();
        final AtomicInteger confirmCount = new AtomicInteger();
        JsonNode lastNode;

        public TestDispatcher(ObjectMapper mapper, AmbulanceConnectionRegistry registry) {
            super(mapper, registry);
        }

        @Override
        protected void handleHello(SocketChannel channel, ConnectionAttachment attachment, JsonNode rootNode) {
            helloCount.incrementAndGet();
            this.lastNode = rootNode;
        }

        @Override
        protected void handleDelivered(SocketChannel channel, ConnectionAttachment attachment, JsonNode rootNode) {
            deliveredCount.incrementAndGet();
            this.lastNode = rootNode;
        }

        @Override
        protected void handleConfirm(SocketChannel channel, ConnectionAttachment attachment, JsonNode rootNode) {
            confirmCount.incrementAndGet();
            this.lastNode = rootNode;
        }
    }

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        registry = new AmbulanceConnectionRegistry();
        dispatcher = new TestDispatcher(objectMapper, registry);
        attachment = new ConnectionAttachment();
    }

    @Test
    void dispatch_helloType_shouldRouteToHandleHello() {
        String json = "{\"type\":\"HELLO\",\"ambulanceId\":\"AMB-01\"}";

        dispatcher.dispatch(channel, attachment, json);

        assertEquals(1, dispatcher.helloCount.get());
        assertEquals(0, dispatcher.deliveredCount.get());
        assertEquals(0, dispatcher.confirmCount.get());
        assertNotNull(dispatcher.lastNode);
        assertEquals("AMB-01", dispatcher.lastNode.get("ambulanceId").asText());
    }

    @Test
    void dispatch_deliveredType_shouldRouteToHandleDelivered() {
        String json = "{\"type\":\"DELIVERED\",\"assignmentId\":12,\"ambulanceId\":\"AMB-02\"}";

        dispatcher.dispatch(channel, attachment, json);

        assertEquals(0, dispatcher.helloCount.get());
        assertEquals(1, dispatcher.deliveredCount.get());
        assertEquals(0, dispatcher.confirmCount.get());
        assertEquals(12, dispatcher.lastNode.get("assignmentId").asInt());
    }

    @Test
    void dispatch_confirmType_shouldRouteToHandleConfirm() {
        String json = "{\"type\":\"CONFIRM\",\"actionId\":100,\"status\":\"MISSION_COMPLETED\"}";

        dispatcher.dispatch(channel, attachment, json);

        assertEquals(0, dispatcher.helloCount.get());
        assertEquals(0, dispatcher.deliveredCount.get());
        assertEquals(1, dispatcher.confirmCount.get());
        assertEquals("MISSION_COMPLETED", dispatcher.lastNode.get("status").asText());
    }

    @Test
    void dispatch_unknownType_shouldIgnoreGracefully() {
        String json = "{\"type\":\"UNKNOWN_ACTION\",\"data\":123}";

        dispatcher.dispatch(channel, attachment, json);

        assertEquals(0, dispatcher.helloCount.get());
        assertEquals(0, dispatcher.deliveredCount.get());
        assertEquals(0, dispatcher.confirmCount.get());
    }

    @Test
    void dispatch_missingTypeOrMalformedJson_shouldHandleGracefullyWithoutException() {
        dispatcher.dispatch(channel, attachment, "{\"noTypeField\":true}");
        dispatcher.dispatch(channel, attachment, "{invalid-json-text");
        dispatcher.dispatch(channel, attachment, "");
        dispatcher.dispatch(channel, attachment, null);

        assertEquals(0, dispatcher.helloCount.get());
        assertEquals(0, dispatcher.deliveredCount.get());
        assertEquals(0, dispatcher.confirmCount.get());
    }
}
