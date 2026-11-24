package com.rescuelink.tcpserver;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.channels.SocketChannel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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

    public TcpMessageDispatcher(
            ObjectMapper objectMapper,
            AmbulanceConnectionRegistry connectionRegistry
    ) {
        this.objectMapper = objectMapper;
        this.connectionRegistry = connectionRegistry;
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
                case "CONFIRM" -> handleConfirm(channel, attachment, rootNode);
                default -> log.warn("Unknown TCP message type '{}' received: {}", type, rawJson);
            }
        } catch (Exception e) {
            log.error("Failed to parse inbound TCP JSON message: {} (payload: '{}')", e.getMessage(), rawJson);
        }
    }

    /**
     * Handles ambulance vehicle HELLO handshake. 
     */
    protected void handleHello(SocketChannel channel, ConnectionAttachment attachment, JsonNode rootNode) {
        log.debug("Dispatching HELLO message: {}", rootNode);
    }

    /**
     * Handles TLS assignment delivery ACK. 
    protected void handleDelivered(SocketChannel channel, ConnectionAttachment attachment, JsonNode rootNode) {
        log.debug("Dispatching DELIVERED message: {}", rootNode);
    }

    /**
     * Handles operator action confirmation ACK. 
     */
    protected void handleConfirm(SocketChannel channel, ConnectionAttachment attachment, JsonNode rootNode) {
        log.debug("Dispatching CONFIRM message: {}", rootNode);
    }

    public ObjectMapper getObjectMapper() {
        return objectMapper;
    }

    public AmbulanceConnectionRegistry getConnectionRegistry() {
        return connectionRegistry;
    }
}
