package com.rescuelink.tcpserver;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

@Component
public class TcpControlServer {
    private final ObjectMapper mapper = new ObjectMapper();
    private final Map<String, SocketChannel> registered = new ConcurrentHashMap<>();
    private final Map<SocketChannel, ReadState> reads = new ConcurrentHashMap<>();
    private final Map<String, Consumer<JsonNode>> confirmationHandlers = new ConcurrentHashMap<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private volatile ServerSocketChannel serverChannel;
    private volatile boolean running;

    @Value("${rescuelink.tcp.port:9001}")
    private int port;

    @PostConstruct
    public void start() {
        running = true;
        executor.submit(this::run);
    }

    @PreDestroy
    public void stop() throws IOException {
        running = false;
        executor.shutdownNow();
        if (serverChannel != null) serverChannel.close();
    }

    public boolean isConnected(String ambulanceId) {
        SocketChannel channel = registered.get(ambulanceId);
        return channel != null && channel.isOpen();
    }

    public void onConfirmation(String actionId, Consumer<JsonNode> handler) {
        confirmationHandlers.put(actionId, handler);
    }

    public void removeConfirmation(String actionId) {
        confirmationHandlers.remove(actionId);
    }

    public boolean send(String ambulanceId, ObjectNode message) {
        SocketChannel channel = registered.get(ambulanceId);
        if (channel == null || !channel.isOpen()) return false;
        ByteBuffer frame = encode(message);
        synchronized (channel) {
            try {
                while (frame.hasRemaining()) {
                    if (channel.write(frame) < 0) return false;
                }
                return true;
            } catch (IOException exception) {
                registered.remove(ambulanceId, channel);
                return false;
            }
        }
    }

    private void run() {
        try (Selector selector = Selector.open();
             ServerSocketChannel server = ServerSocketChannel.open()) {
            serverChannel = server;
            server.configureBlocking(false);
            server.bind(new InetSocketAddress("0.0.0.0", port));
            server.register(selector, SelectionKey.OP_ACCEPT);

            while (running) {
                if (selector.select(250) == 0) continue;
                Iterator<SelectionKey> keys = selector.selectedKeys().iterator();
                while (keys.hasNext()) {
                    SelectionKey key = keys.next();
                    keys.remove();
                    if (!key.isValid()) continue;
                    if (key.isAcceptable()) accept(selector, server);
                    if (key.isReadable()) read(key);
                }
            }
        } catch (IOException exception) {
            if (running) throw new IllegalStateException("TCP control server stopped", exception);
        }
    }

    private void accept(Selector selector, ServerSocketChannel server) throws IOException {
        SocketChannel channel = server.accept();
        if (channel == null) return;
        channel.configureBlocking(false);
        channel.register(selector, SelectionKey.OP_READ);
        reads.put(channel, new ReadState());
    }

    private void read(SelectionKey key) {
        SocketChannel channel = (SocketChannel) key.channel();
        ReadState readState = reads.computeIfAbsent(channel, ignored -> new ReadState());
        ByteBuffer buffer = ByteBuffer.allocate(8192);
        try {
            int count = channel.read(buffer);
            if (count < 0) {
                disconnect(channel);
                return;
            }
            if (count == 0) return;
            buffer.flip();
            byte[] bytes = new byte[buffer.remaining()];
            buffer.get(bytes);
            for (JsonNode message : readState.append(bytes)) processMessage(channel, message);
        } catch (IOException | IllegalArgumentException exception) {
            disconnect(channel);
        }
    }

    private void disconnect(SocketChannel channel) {
        registered.entrySet().removeIf(entry -> entry.getValue() == channel);
        reads.remove(channel);
        try { channel.close(); } catch (IOException ignored) {}
    }

    private void processMessage(SocketChannel channel, JsonNode message) {
        String type = text(message, "type");
        if ("HELLO".equals(type)) {
            String ambulanceId = text(message, "ambulanceId");
            if (ambulanceId != null) {
                registered.put(ambulanceId, channel);
            }
            return;
        }
        if ("CONFIRM".equals(type) || "REJECT".equals(type)) {
            String actionId = text(message, "actionId");
            if (actionId != null) {
                Consumer<JsonNode> handler = confirmationHandlers.remove(actionId);
                if (handler != null) handler.accept(message);
            }
        }
    }

    private ByteBuffer encode(ObjectNode message) {
        try {
            if (!message.has("timestampEpochMs")) {
                message.put("timestampEpochMs", Instant.now().toEpochMilli());
            }
            byte[] json = mapper.writeValueAsBytes(message);
            ByteBuffer frame = ByteBuffer.allocate(4 + json.length);
            frame.putInt(json.length).put(json).flip();
            return frame;
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to encode TCP message", exception);
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    private static final class ReadState {
        private byte[] buffered = new byte[0];

        private List<JsonNode> append(byte[] bytes) {
            byte[] combined = new byte[buffered.length + bytes.length];
            System.arraycopy(buffered, 0, combined, 0, buffered.length);
            System.arraycopy(bytes, 0, combined, buffered.length, bytes.length);
            buffered = combined;

            ObjectMapper mapper = new ObjectMapper();
            List<JsonNode> messages = new ArrayList<>();
            int offset = 0;
            while (buffered.length - offset >= 4) {
                int length = ByteBuffer.wrap(buffered, offset, 4).getInt();
                if (length < 0 || length > 16 * 1024 * 1024) {
                    throw new IllegalArgumentException("Invalid TCP frame length");
                }
                if (buffered.length - offset - 4 < length) break;
                try {
                    messages.add(mapper.readTree(
                            new String(buffered, offset + 4, length, StandardCharsets.UTF_8)));
                } catch (IOException exception) {
                    throw new IllegalArgumentException("Invalid TCP JSON", exception);
                }
                offset += 4 + length;
            }
            if (offset > 0) {
                byte[] remaining = new byte[buffered.length - offset];
                System.arraycopy(buffered, offset, remaining, 0, remaining.length);
                buffered = remaining;
            }
            return messages;
        }
    }
}
