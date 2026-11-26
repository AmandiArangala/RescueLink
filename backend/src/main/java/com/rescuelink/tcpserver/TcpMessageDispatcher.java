package com.rescuelink.tcpserver;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rescuelink.event.ActionConfirmedEvent;
import com.rescuelink.event.AmbulanceRegisteredEvent;
import com.rescuelink.event.AssignmentDeliveredEvent;
import com.rescuelink.event.SimulatorReplyEvent;
import java.nio.channels.SocketChannel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * Parses and routes inbound JSON messages received over the Java NIO TCP Server
 * based on the "type" property ("HELLO", "DELIVERED", "CONFIRM").
 * Matches docs/api-contract.md (Section 7: Simulator networking).
 */
@Component
public class TcpMessageDispatcher {

    private static final Logger log = LoggerFactory.getLogger(TcpMessageDispatcher.class);

    private final ObjectMapper objectMapper;
    private final AmbulanceConnectionRegistry connectionRegistry;
    private final ApplicationEventPublisher eventPublisher;

    @Autowired
    public TcpMessageDispatcher(
            AmbulanceConnectionRegistry connectionRegistry,
            ApplicationEventPublisher eventPublisher
    ) {
        this(new ObjectMapper(), connectionRegistry, eventPublisher);
    }

    public TcpMessageDispatcher(
            ObjectMapper objectMapper,
            AmbulanceConnectionRegistry connectionRegistry,
            ApplicationEventPublisher eventPublisher
    ) {
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
        this.connectionRegistry = connectionRegistry;
        this.eventPublisher = eventPublisher;
    }

    public TcpMessageDispatcher(
            ObjectMapper objectMapper,
            AmbulanceConnectionRegistry connectionRegistry
    ) {
        this(objectMapper, connectionRegistry, null);
    }

    /**
     * Parses the raw JSON frame string and dispatches to the corresponding handler.
     *
     * @param channel the SocketChannel the message was received on
     * @param attachment the ConnectionAttachment storing session state
     * @param rawJson the UTF-8 JSON message payload
     */
    public void dispatch(SocketChannel channel, ConnectionAttachment attachment, String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            log.warn("Received empty or blank TCP message payload, ignoring.");
            return;
        }

        try {
            JsonNode rootNode = objectMapper.readTree(rawJson);
            if (!rootNode.hasNonNull("type")) {
                log.warn("TCP message missing required 'type' property: {}", rawJson);
                return;
            }

            String type = rootNode.get("type").asText().trim().toUpperCase();

            switch (type) {
                case "HELLO" -> handleHello(channel, attachment, rootNode);
                case "DELIVERED" -> handleDelivered(channel, attachment, rootNode);
                case "CONFIRM" -> {
                    handleConfirm(channel, attachment, rootNode);
                    publishReply(attachment, rootNode);
                }
                case "REJECT" -> {
                    attachment.updateActivity();
                    publishReply(attachment, rootNode);
                    log.info("Simulator rejected action [{}]: {}",
                            rootNode.path("actionId").asText(null), rootNode.path("reason").asText(null));
                }
                default -> log.warn("Unknown TCP message type '{}' received: {}", type, rawJson);
            }
        } catch (Exception e) {
            log.error("Failed to parse inbound TCP JSON message: {} (payload: '{}')", e.getMessage(), rawJson);
        }
    }

    /**
     * Handles ambulance vehicle HELLO handshake.
     * Extracts ambulanceId, updates attachment, and registers the channel in the registry.
     */
    protected void handleHello(SocketChannel channel, ConnectionAttachment attachment, JsonNode rootNode) {
        if (!rootNode.hasNonNull("ambulanceId")) {
            log.warn("HELLO message missing required 'ambulanceId' property: {}", rootNode);
            return;
        }

        String ambulanceId = rootNode.get("ambulanceId").asText().trim();
        if (ambulanceId.isEmpty()) {
            log.warn("HELLO message has empty 'ambulanceId' property: {}", rootNode);
            return;
        }

        attachment.setAmbulanceId(ambulanceId);
        attachment.updateActivity();
        connectionRegistry.register(ambulanceId, channel);

        if (eventPublisher != null) {
            eventPublisher.publishEvent(new AmbulanceRegisteredEvent(ambulanceId));
        }

        log.info("Successfully registered ambulance [{}] on TCP control channel", ambulanceId);
    }

    /**
     * Handles TLS assignment delivery ACK from ambulance simulator.
     * Expects: {"type":"DELIVERED", "assignmentId":12, "ambulanceId":"AMB-01"}
     */
    protected void handleDelivered(SocketChannel channel, ConnectionAttachment attachment, JsonNode rootNode) {
        if (!rootNode.hasNonNull("assignmentId")) {
            log.warn("DELIVERED message missing required 'assignmentId': {}", rootNode);
            return;
        }

        long assignmentId = rootNode.get("assignmentId").asLong();
        String ambulanceId = rootNode.hasNonNull("ambulanceId")
                ? rootNode.get("ambulanceId").asText().trim()
                : attachment.getAmbulanceId();

        attachment.updateActivity();

        if (eventPublisher != null) {
            eventPublisher.publishEvent(new AssignmentDeliveredEvent(assignmentId, ambulanceId));
        }

        log.info("Processed DELIVERED ACK for assignment [{}] (ambulance: {})", assignmentId, ambulanceId);
    }

    /**
     * Handles operator action confirmation ACK from ambulance simulator.
     * Expects: {"type":"CONFIRM", "actionId":"...", "status":"ACCEPTED", ...}
     */
    protected void handleConfirm(SocketChannel channel, ConnectionAttachment attachment, JsonNode rootNode) {
        String actionId = rootNode.hasNonNull("actionId")
                ? rootNode.get("actionId").asText().trim()
                : null;
        String status = rootNode.hasNonNull("status")
                ? rootNode.get("status").asText().trim()
                : null;

        if (actionId == null && status == null) {
            log.warn("CONFIRM message missing both 'actionId' and 'status': {}", rootNode);
            return;
        }

        Long assignmentId = rootNode.hasNonNull("assignmentId")
                ? rootNode.get("assignmentId").asLong()
                : null;
        String ambulanceId = rootNode.hasNonNull("ambulanceId")
                ? rootNode.get("ambulanceId").asText().trim()
                : attachment.getAmbulanceId();

        attachment.updateActivity();

        if (eventPublisher != null) {
            eventPublisher.publishEvent(new ActionConfirmedEvent(actionId, status, assignmentId, ambulanceId));
        }

        log.info("Processed CONFIRM ACK for action [{}] with status [{}] (ambulance: {})", actionId, status, ambulanceId);
    }

    /**
     * Hand the whole CONFIRM/REJECT message to whoever is waiting on its
     * actionId (the operator flow, via {@link TcpControlServer}).
     */
    private void publishReply(ConnectionAttachment attachment, JsonNode rootNode) {
        if (eventPublisher == null || !rootNode.hasNonNull("actionId")) {
            return;
        }
        String ambulanceId = rootNode.hasNonNull("ambulanceId")
                ? rootNode.get("ambulanceId").asText().trim()
                : attachment.getAmbulanceId();
        eventPublisher.publishEvent(new SimulatorReplyEvent(
                rootNode.get("actionId").asText().trim(), ambulanceId, rootNode));
    }

    public ObjectMapper getObjectMapper() {
        return objectMapper;
    }

    public AmbulanceConnectionRegistry getConnectionRegistry() {
        return connectionRegistry;
    }
}
