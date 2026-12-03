package com.rescuelink.tcpserver;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.rescuelink.event.SimulatorReplyEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Operator-facing view of the simulator control channel.
 *
 * <p>The TCP port (9001) is owned by {@link NioTcpServer}; this class does not
 * bind a socket of its own. It sends operator commands through that server and
 * hands each simulator CONFIRM/REJECT back to the handler waiting on its
 * {@code actionId}.</p>
 */
@Component
public class TcpControlServer {

    private static final Logger log = LoggerFactory.getLogger(TcpControlServer.class);

    private final NioTcpServer tcpServer;
    private final AmbulanceConnectionRegistry connections;
    private final ObjectMapper mapper = new ObjectMapper();
    private final Map<String, Consumer<JsonNode>> confirmationHandlers = new ConcurrentHashMap<>();

    public TcpControlServer(NioTcpServer tcpServer, AmbulanceConnectionRegistry connections) {
        this.tcpServer = tcpServer;
        this.connections = connections;
    }

    public boolean isConnected(String ambulanceId) {
        return connections.isConnected(ambulanceId);
    }

    public void onConfirmation(String actionId, Consumer<JsonNode> handler) {
        confirmationHandlers.put(actionId, handler);
    }

    public void removeConfirmation(String actionId) {
        confirmationHandlers.remove(actionId);
    }

    public boolean send(String ambulanceId, ObjectNode message) {
        if (!message.has("timestampEpochMs")) {
            message.put("timestampEpochMs", Instant.now().toEpochMilli());
        }
        try {
            return tcpServer.sendFramedMessage(ambulanceId, mapper.writeValueAsString(message));
        } catch (IOException exception) {
            log.warn("Could not send {} to ambulance [{}]: {}",
                    message.path("type").asText(), ambulanceId, exception.getMessage());
            return false;
        }
    }

    @EventListener
    public void onSimulatorReply(SimulatorReplyEvent event) {
        Consumer<JsonNode> handler = confirmationHandlers.remove(event.actionId());
        if (handler != null) {
            handler.accept(event.message());
        }
    }
}
