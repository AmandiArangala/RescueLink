package com.rescuelink.simulator;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class SimulatorClient {
    private static final Logger LOG = Logger.getLogger(SimulatorClient.class.getName());
    private static final long RECONNECT_DELAY_MS = 2_000;

    private final String ambulanceId;
    private final String host;
    private final int port;
    private final AmbulanceState state = new AmbulanceState();
    private final ProtocolCodec codec = new ProtocolCodec();

    // Messages handed in from other threads (e.g. the TLS client's DELIVERED ack)
    // to be written on the control channel; the selector is woken to flush them.
    private final ConcurrentLinkedQueue<ByteBuffer> pendingOutbound = new ConcurrentLinkedQueue<>();
    private volatile Selector selector;

    public SimulatorClient(String ambulanceId, String host, int port) {
        this.ambulanceId = ambulanceId;
        this.host = host;
        this.port = port;
    }

    public void run() throws InterruptedException {
        while (!Thread.currentThread().isInterrupted()) {
            try {
                connectOnce();
            } catch (IOException | IllegalArgumentException exception) {
                LOG.log(Level.WARNING, "Connection lost: {0}", exception.getMessage());
            }
            LOG.log(Level.INFO, "Reconnecting in {0} ms", RECONNECT_DELAY_MS);
            Thread.sleep(RECONNECT_DELAY_MS);
        }
    }

    private void connectOnce() throws IOException {
        try (Selector selector = Selector.open();
             SocketChannel channel = SocketChannel.open()) {
            channel.configureBlocking(false);
            channel.connect(new InetSocketAddress(host, port));

            while (!channel.finishConnect()) {
                Thread.sleep(10);
            }

            channel.register(selector, SelectionKey.OP_READ);
            this.selector = selector;

            Deque<ByteBuffer> outgoing = new ArrayDeque<>();
            ObjectNode hello = codec.baseMessage("HELLO", ambulanceId);
            hello.put("protocolVersion", "1.0");
            enqueue(outgoing, hello);

            ProtocolCodec.FramedReader reader = new ProtocolCodec.FramedReader(codec);
            ByteBuffer readBuffer = ByteBuffer.allocate(8192);
            LOG.log(Level.INFO, "Connected to {0}:{1} as {2}", new Object[]{host, port, ambulanceId});

            while (channel.isOpen()) {
                // Flush anything queued from other threads (TLS DELIVERED acks),
                // then block until there is I/O or sendOverControlChannel wakes us.
                drainPending(outgoing);
                updateInterest(channel, selector, outgoing);
                selector.select();

                Iterator<SelectionKey> keys = selector.selectedKeys().iterator();
                while (keys.hasNext()) {
                    SelectionKey key = keys.next();
                    keys.remove();

                    if (!key.isValid()) continue;
                    SocketChannel selected = (SocketChannel) key.channel();

                    if (key.isReadable()) {
                        readBuffer.clear();
                        int count = selected.read(readBuffer);
                        if (count < 0) throw new IOException("Server closed the TCP connection");
                        if (count == 0) continue;

                        readBuffer.flip();
                        byte[] bytes = new byte[readBuffer.remaining()];
                        readBuffer.get(bytes);
                        List<JsonNode> messages = reader.append(bytes);
                        for (JsonNode message : messages) {
                            handleMessage(message, outgoing);
                            updateInterest(selected, selector, outgoing);
                        }
                    }

                    if (key.isWritable() && !outgoing.isEmpty()) {
                        writeOutgoing(selected, outgoing);
                        updateInterest(selected, selector, outgoing);
                    }
                }
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalArgumentException("Simulator interrupted", exception);
        } finally {
            this.selector = null;
        }
    }

    /** Shared ambulance state, so the TLS client can mark the unit ASSIGNED. */
    public AmbulanceState state() {
        return state;
    }

    /**
     * Thread-safe: queue a message to be written on the TCP control channel
     * (e.g. the DELIVERED ack after a TLS assignment) and wake the selector so
     * it is flushed promptly.
     */
    public void sendOverControlChannel(ObjectNode message) {
        pendingOutbound.add(codec.encode(message));
        Selector current = this.selector;
        if (current != null) {
            current.wakeup();
        }
    }

    private void drainPending(Deque<ByteBuffer> outgoing) {
        ByteBuffer buffer;
        while ((buffer = pendingOutbound.poll()) != null) {
            outgoing.add(buffer);
        }
    }

    private void handleMessage(JsonNode message, Deque<ByteBuffer> outgoing) {
        String type = ProtocolCodec.text(message, "type");
        LOG.log(Level.INFO, "Received {0}: {1}", new Object[]{type, message});
        if (type == null) return;

        switch (type) {
            case "ASSIGNMENT":
                handleAssignment(message, outgoing);
                break;
            case "APPLY_DECISION":
                handleDecision(message, outgoing);
                break;
            case "APPLY_STATUS":
                handleStatus(message, outgoing);
                break;
            default:
                LOG.log(Level.WARNING, "Unknown command type: {0}", type);
        }
    }

    private void handleAssignment(JsonNode message, Deque<ByteBuffer> outgoing) {
        Long assignmentId = ProtocolCodec.longValue(message, "assignmentId");
        if (assignmentId == null) {
            LOG.warning("ASSIGNMENT missing assignmentId");
            return;
        }
        state.assign(assignmentId);

        ObjectNode ack = codec.baseMessage("DELIVERED", ambulanceId);
        ack.put("assignmentId", assignmentId);
        enqueue(outgoing, ack);
        LOG.log(Level.INFO, "Assignment {0} delivered", assignmentId);
    }

    private void handleDecision(JsonNode message, Deque<ByteBuffer> outgoing) {
        String actionId = ProtocolCodec.text(message, "actionId");
        String decision = ProtocolCodec.text(message, "decision");
        Long assignmentId = ProtocolCodec.longValue(message, "assignmentId");
        if (actionId == null || decision == null || assignmentId == null) {
            reject(outgoing, "APPLY_DECISION", actionId, "VALIDATION_FAILED");
            return;
        }

        try {
            String newStatus = state.applyDecision(actionId, assignmentId, decision);
            String assignmentStatus = "ACCEPT".equals(decision) ? "ACCEPTED" : "DECLINED";

            ObjectNode confirm = codec.baseMessage("CONFIRM", ambulanceId);
            confirm.put("command", "APPLY_DECISION");
            confirm.put("actionId", actionId);
            confirm.put("assignmentId", assignmentId);
            confirm.put("decision", decision);
            confirm.put("ambulanceStatus", newStatus);
            confirm.put("assignmentStatus", assignmentStatus);
            enqueue(outgoing, confirm);
            LOG.log(Level.INFO, "Decision {0} applied; ambulance is {1}", new Object[]{decision, newStatus});
        } catch (AmbulanceState.InvalidTransitionException exception) {
            reject(outgoing, "APPLY_DECISION", actionId, "INVALID_STATE");
            LOG.log(Level.WARNING, "Decision rejected: {0}", exception.getMessage());
        }
    }

    private void handleStatus(JsonNode message, Deque<ByteBuffer> outgoing) {
        String actionId = ProtocolCodec.text(message, "actionId");
        String action = ProtocolCodec.text(message, "action");
        if (actionId == null || action == null) {
            reject(outgoing, "APPLY_STATUS", actionId, "VALIDATION_FAILED");
            return;
        }

        try {
            String newStatus = state.applyStatus(actionId, action);
            ObjectNode confirm = codec.baseMessage("CONFIRM", ambulanceId);
            confirm.put("command", "APPLY_STATUS");
            confirm.put("actionId", actionId);
            if (message.get("assignmentId") != null) {
                confirm.set("assignmentId", message.get("assignmentId"));
            }
            confirm.put("action", action);
            confirm.put("ambulanceStatus", newStatus);
            enqueue(outgoing, confirm);
            LOG.log(Level.INFO, "Status {0} applied; ambulance is {1}", new Object[]{action, newStatus});
        } catch (AmbulanceState.InvalidTransitionException exception) {
            reject(outgoing, "APPLY_STATUS", actionId, "INVALID_STATE");
            LOG.log(Level.WARNING, "Status rejected: {0}", exception.getMessage());
        }
    }

    private void reject(Deque<ByteBuffer> outgoing, String command, String actionId, String reason) {
        ObjectNode reject = codec.baseMessage("REJECT", ambulanceId);
        reject.put("command", command);
        if (actionId != null) reject.put("actionId", actionId);
        reject.put("reason", reason);
        enqueue(outgoing, reject);
    }

    private void enqueue(Deque<ByteBuffer> outgoing, ObjectNode message) {
        outgoing.add(codec.encode(message));
    }

    private void writeOutgoing(SocketChannel channel, Deque<ByteBuffer> outgoing) throws IOException {
        while (!outgoing.isEmpty()) {
            ByteBuffer frame = outgoing.peek();
            channel.write(frame);
            if (frame.hasRemaining()) break;
            outgoing.removeFirst();
        }
    }

    private void updateInterest(SocketChannel channel, Selector selector, Deque<ByteBuffer> outgoing) {
        SelectionKey key = channel.keyFor(selector);
        if (key != null && key.isValid()) {
            int interest = SelectionKey.OP_READ;
            if (!outgoing.isEmpty()) interest |= SelectionKey.OP_WRITE;
            key.interestOps(interest);
        }
    }
}
