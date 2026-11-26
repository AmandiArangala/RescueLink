package com.rescuelink.tcpserver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rescuelink.event.ActionConfirmedEvent;
import com.rescuelink.event.AmbulanceRegisteredEvent;
import com.rescuelink.event.AssignmentDeliveredEvent;
import com.rescuelink.event.SimulatorReplyEvent;
import java.nio.channels.SocketChannel;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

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

    @Mock
    private SocketChannel channel2;

    @Mock
    private ApplicationEventPublisher eventPublisher;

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

    @Test
    void realDispatcher_handleHello_shouldRegisterAmbulanceAndPublishEvent() {
        when(channel.isOpen()).thenReturn(true);
        TcpMessageDispatcher realDispatcher = new TcpMessageDispatcher(objectMapper, registry, eventPublisher);

        String json = "{\"type\":\"HELLO\",\"ambulanceId\":\"AMB-01\"}";
        realDispatcher.dispatch(channel, attachment, json);

        assertEquals("AMB-01", attachment.getAmbulanceId());
        assertTrue(registry.isConnected("AMB-01"));
        assertEquals(Optional.of(channel), registry.getChannel("AMB-01"));
        verify(eventPublisher).publishEvent(new AmbulanceRegisteredEvent("AMB-01"));
    }

    @Test
    void realDispatcher_handleHello_missingOrBlankAmbulanceId_shouldNotRegister() {
        TcpMessageDispatcher realDispatcher = new TcpMessageDispatcher(objectMapper, registry, eventPublisher);

        realDispatcher.dispatch(channel, attachment, "{\"type\":\"HELLO\"}");
        assertNull(attachment.getAmbulanceId());
        assertEquals(0, registry.getActiveConnectionCount());

        realDispatcher.dispatch(channel, attachment, "{\"type\":\"HELLO\",\"ambulanceId\":\"   \"}");
        assertNull(attachment.getAmbulanceId());
        assertEquals(0, registry.getActiveConnectionCount());
    }

    @Test
    void realDispatcher_handleDelivered_shouldPublishAssignmentDeliveredEvent() {
        TcpMessageDispatcher realDispatcher = new TcpMessageDispatcher(objectMapper, registry, eventPublisher);

        String json = "{\"type\":\"DELIVERED\",\"assignmentId\":42,\"ambulanceId\":\"AMB-01\"}";
        realDispatcher.dispatch(channel, attachment, json);

        verify(eventPublisher).publishEvent(new AssignmentDeliveredEvent(42L, "AMB-01"));
    }

    @Test
    void realDispatcher_handleDelivered_missingAssignmentId_shouldNotPublish() {
        TcpMessageDispatcher realDispatcher = new TcpMessageDispatcher(objectMapper, registry, eventPublisher);

        realDispatcher.dispatch(channel, attachment, "{\"type\":\"DELIVERED\",\"ambulanceId\":\"AMB-01\"}");
        // missing assignmentId should be ignored safely
    }

    @Test
    void realDispatcher_handleConfirm_shouldPublishActionConfirmedEvent() {
        TcpMessageDispatcher realDispatcher = new TcpMessageDispatcher(objectMapper, registry, eventPublisher);

        String json = "{\"type\":\"CONFIRM\",\"actionId\":\"ACT-101\",\"status\":\"ACCEPTED\",\"assignmentId\":42,\"ambulanceId\":\"AMB-01\"}";
        realDispatcher.dispatch(channel, attachment, json);

        verify(eventPublisher).publishEvent(new ActionConfirmedEvent("ACT-101", "ACCEPTED", 42L, "AMB-01"));
    }

    @Test
    void realDispatcher_handleConfirm_fallbackAmbulanceIdFromAttachment() {
        attachment.setAmbulanceId("AMB-02");
        TcpMessageDispatcher realDispatcher = new TcpMessageDispatcher(objectMapper, registry, eventPublisher);

        String json = "{\"type\":\"CONFIRM\",\"actionId\":\"ACT-202\",\"status\":\"MISSION_COMPLETED\"}";
        realDispatcher.dispatch(channel, attachment, json);

        verify(eventPublisher).publishEvent(new ActionConfirmedEvent("ACT-202", "MISSION_COMPLETED", null, "AMB-02"));
    }

    @Test
    void realDispatcher_confirm_shouldPublishFullReplyForOperatorFlow() throws Exception {
        TcpMessageDispatcher realDispatcher = new TcpMessageDispatcher(objectMapper, registry, eventPublisher);

        String json = "{\"type\":\"CONFIRM\",\"actionId\":\"ACT-303\",\"decision\":\"ACCEPT\",\"ambulanceId\":\"AMB-01\"}";
        realDispatcher.dispatch(channel, attachment, json);

        verify(eventPublisher).publishEvent(
                new SimulatorReplyEvent("ACT-303", "AMB-01", objectMapper.readTree(json)));
    }

    @Test
    void realDispatcher_reject_shouldPublishReplyWithAttachmentAmbulanceId() throws Exception {
        attachment.setAmbulanceId("AMB-03");
        TcpMessageDispatcher realDispatcher = new TcpMessageDispatcher(objectMapper, registry, eventPublisher);

        String json = "{\"type\":\"REJECT\",\"actionId\":\"ACT-404\",\"reason\":\"INVALID_STATE\"}";
        realDispatcher.dispatch(channel, attachment, json);

        verify(eventPublisher).publishEvent(
                new SimulatorReplyEvent("ACT-404", "AMB-03", objectMapper.readTree(json)));
    }
}
