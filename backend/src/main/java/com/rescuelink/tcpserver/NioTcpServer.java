package com.rescuelink.tcpserver;

import com.rescuelink.config.TcpServerProperties;
import com.rescuelink.event.AmbulanceDisconnectedEvent;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.ClosedSelectorException;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * High-performance, non-blocking Java NIO TCP Server running on port 9001.
 * Uses a single ServerSocketChannel and Selector event loop to handle concurrent
 * simulator socket connections, frame decoding, and bidirectional dispatching.
 * Matches docs/api-contract.md (Section 7: Simulator networking).
 */
@Component
public class NioTcpServer {

    private static final Logger log = LoggerFactory.getLogger(NioTcpServer.class);

    private final TcpServerProperties properties;
    private final AmbulanceConnectionRegistry connectionRegistry;
    private final TcpMessageDispatcher messageDispatcher;
    private final ApplicationEventPublisher eventPublisher;

    private ServerSocketChannel serverChannel;
    private Selector selector;
    private Thread eventLoopThread;
    private final AtomicBoolean running = new AtomicBoolean(false);

    @Autowired
    public NioTcpServer(
            TcpServerProperties properties,
            AmbulanceConnectionRegistry connectionRegistry,
            TcpMessageDispatcher messageDispatcher,
            ApplicationEventPublisher eventPublisher
    ) {
        this.properties = properties;
        this.connectionRegistry = connectionRegistry;
        this.messageDispatcher = messageDispatcher;
        this.eventPublisher = eventPublisher;
    }

    public NioTcpServer(
            TcpServerProperties properties,
            AmbulanceConnectionRegistry connectionRegistry,
            TcpMessageDispatcher messageDispatcher
    ) {
        this(properties, connectionRegistry, messageDispatcher, null);
    }

    public NioTcpServer(
            TcpServerProperties properties,
            AmbulanceConnectionRegistry connectionRegistry
    ) {
        this(properties, connectionRegistry, new TcpMessageDispatcher(
                new com.fasterxml.jackson.databind.ObjectMapper(),
                connectionRegistry
        ), null);
    }

    /**
     * Initializes the non-blocking ServerSocketChannel and Selector, binds to the configured port,
     * and launches the event loop in a background daemon thread.
     */
    @PostConstruct
    public synchronized void start() throws IOException {
        if (!properties.isEnabled()) {
            log.info("NIO TCP Server is disabled via rescuelink.tcp.enabled configuration.");
            return;
        }

        if (running.get()) {
            log.warn("NIO TCP Server is already running.");
            return;
        }

        try {
            selector = Selector.open();
            serverChannel = ServerSocketChannel.open();
            serverChannel.configureBlocking(false);

            InetSocketAddress bindAddress = new InetSocketAddress(properties.getHost(), properties.getPort());
            serverChannel.bind(bindAddress);
            serverChannel.register(selector, SelectionKey.OP_ACCEPT);

            running.set(true);
            int boundPort = serverChannel.socket().getLocalPort();

            eventLoopThread = new Thread(this::runEventLoop, "nio-tcp-server");
            eventLoopThread.setDaemon(true);
            eventLoopThread.start();

            log.info("Java NIO TCP Server successfully bound to {}:{} and listening for connections",
                    properties.getHost(), boundPort);
        } catch (IOException e) {
            log.error("Failed to start Java NIO TCP Server on {}:{}: {}",
                    properties.getHost(), properties.getPort(), e.getMessage());
            stop();
            throw e;
        }
    }

    /**
     * Main event loop executing non-blocking Selector.select() to dispatch I/O readiness events.
     */
    private void runEventLoop() {
        while (running.get() && selector != null && selector.isOpen()) {
            try {
                int readyChannels = selector.select(500);
                if (readyChannels == 0) {
                    continue;
                }

                Set<SelectionKey> selectedKeys = selector.selectedKeys();
                Iterator<SelectionKey> keyIterator = selectedKeys.iterator();

                while (keyIterator.hasNext()) {
                    SelectionKey key = keyIterator.next();
                    keyIterator.remove();

                    if (!key.isValid()) {
                        continue;
                    }

                    if (key.isAcceptable()) {
                        handleAccept(key);
                    } else if (key.isReadable()) {
                        handleRead(key);
                    }
                }
            } catch (ClosedSelectorException e) {
                log.debug("Selector closed, shutting down NIO TCP event loop");
                break;
            } catch (Exception e) {
                if (running.get()) {
                    log.error("Unexpected error in NIO TCP event loop: {}", e.getMessage(), e);
                }
            }
        }
        log.info("NIO TCP Server event loop terminated.");
    }

    /**
     * Handler for SelectionKey.OP_ACCEPT (new client connection).
     * Accepts incoming non-blocking SocketChannels, attaches a new ConnectionAttachment,
     * and registers the channel with the Selector for OP_READ.
     */
    protected void handleAccept(SelectionKey key) {
        ServerSocketChannel ssc = (ServerSocketChannel) key.channel();
        try {
            SocketChannel clientChannel;
            while ((clientChannel = ssc.accept()) != null) {
                clientChannel.configureBlocking(false);
                clientChannel.socket().setTcpNoDelay(true);
                clientChannel.socket().setKeepAlive(true);

                ConnectionAttachment attachment = new ConnectionAttachment(
                        properties.getBufferSize(),
                        properties.getMaxFrameSize()
                );

                clientChannel.register(selector, SelectionKey.OP_READ, attachment);
                log.info("Accepted TCP connection from simulator client: {}", clientChannel.getRemoteAddress());
            }
        } catch (IOException e) {
            log.error("Failed to accept incoming TCP connection: {}", e.getMessage(), e);
        }
    }

    /**
     * Handler for SelectionKey.OP_READ (inbound framed data ready).
     * Reads available bytes into ConnectionAttachment, extracts complete 4-byte length-prefixed
     * frames, and dispatches each message. Closes channel on EOF (-1) or framing error.
     */
    protected void handleRead(SelectionKey key) {
        SocketChannel channel = (SocketChannel) key.channel();
        ConnectionAttachment attachment = (ConnectionAttachment) key.attachment();

        if (attachment == null) {
            log.warn("No ConnectionAttachment found on SelectionKey for channel: {}", channel);
            closeChannel(key, channel);
            return;
        }

        try {
            List<String> messages = attachment.readFrames(channel);
            for (String message : messages) {
                dispatchMessage(channel, attachment, message);
            }
        } catch (IOException e) {
            log.info("Client disconnected (EOF / IO error): {}", e.getMessage());
            closeChannel(key, channel);
        } catch (IllegalArgumentException e) {
            log.warn("Malformed TCP frame length from client, closing connection: {}", e.getMessage());
            closeChannel(key, channel);
        } catch (Exception e) {
            log.error("Unexpected error reading from client: {}", e.getMessage(), e);
            closeChannel(key, channel);
        }
    }

    /**
     * Dispatches a decoded framed JSON message.
     * Delegated to TcpMessageDispatcher.
     */
    protected void dispatchMessage(SocketChannel channel, ConnectionAttachment attachment, String message) {
        messageDispatcher.dispatch(channel, attachment, message);
    }

    /**
     * Cleans up channel resources, cancels selection key, unregisters from registry,
     * and publishes an AmbulanceDisconnectedEvent if the client had registered.
     */
    protected void closeChannel(SelectionKey key, SocketChannel channel) {
        String ambulanceId = null;

        if (key != null && key.attachment() instanceof ConnectionAttachment att) {
            ambulanceId = att.getAmbulanceId();
        }

        try {
            if (channel != null) {
                Optional<String> unregId = connectionRegistry.unregister(channel);
                if (ambulanceId == null && unregId.isPresent()) {
                    ambulanceId = unregId.get();
                }
            }
        } catch (Exception ignore) {
        }

        try {
            if (key != null) {
                key.cancel();
            }
        } catch (Exception ignore) {
        }

        try {
            if (channel != null && channel.isOpen()) {
                channel.close();
            }
        } catch (IOException ignore) {
        }

        if (ambulanceId != null) {
            log.info("Ambulance [{}] disconnected: channel closed and unregistered", ambulanceId);
            if (eventPublisher != null) {
                eventPublisher.publishEvent(new AmbulanceDisconnectedEvent(ambulanceId));
            }
        }
    }

    /**
     * Sends a framed JSON message to a target SocketChannel using 4-byte big-endian framing.
     * Thread-safe across concurrent sender threads.
     *
     * @param channel the destination SocketChannel
     * @param jsonPayload the UTF-8 JSON message string
     * @throws IOException if channel is closed or a network write error occurs
     */
    public void sendFramedMessage(SocketChannel channel, String jsonPayload) throws IOException {
        if (channel == null || !channel.isOpen()) {
            throw new IOException("Cannot send message on a null or closed SocketChannel");
        }
        if (jsonPayload == null) {
            throw new IllegalArgumentException("Payload must not be null");
        }

        ByteBuffer frameBuffer = ConnectionAttachment.encodeFrame(jsonPayload);

        synchronized (channel) {
            while (frameBuffer.hasRemaining()) {
                int written = channel.write(frameBuffer);
                if (written == 0) {
                    Thread.yield();
                }
            }
        }
        log.debug("Sent framed TCP message ({} bytes) to client", frameBuffer.capacity());
    }

    /**
     * Sends a framed JSON message to an ambulance simulator by its registered ambulance ID.
     *
     * @param ambulanceId the target ambulance identifier (e.g. "AMB-01")
     * @param jsonPayload the UTF-8 JSON message string
     * @return true if target ambulance was connected and message was transmitted, false otherwise
     * @throws IOException if network transmission fails
     */
    public boolean sendFramedMessage(String ambulanceId, String jsonPayload) throws IOException {
        Optional<SocketChannel> channelOpt = connectionRegistry.getChannel(ambulanceId);
        if (channelOpt.isEmpty()) {
            log.warn("Cannot send message to ambulance [{}]: vehicle is not connected on TCP control port", ambulanceId);
            return false;
        }

        sendFramedMessage(channelOpt.get(), jsonPayload);
        return true;
    }

    /**
     * Serializes an arbitrary payload object to JSON and transmits it to a target ambulance.
     */
    public boolean sendFramedMessage(String ambulanceId, Object payloadObject) throws IOException {
        String json = messageDispatcher.getObjectMapper().writeValueAsString(payloadObject);
        return sendFramedMessage(ambulanceId, json);
    }

    /**
     * Gracefully stops the NIO TCP Server, closing channels, selector, and active client connections.
     */
    @PreDestroy
    public synchronized void stop() {
        if (!running.compareAndSet(true, false)) {
            return;
        }

        log.info("Stopping Java NIO TCP Server...");

        if (selector != null) {
            selector.wakeup();
        }

        if (eventLoopThread != null && eventLoopThread.isAlive()) {
            try {
                eventLoopThread.join(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        try {
            if (serverChannel != null && serverChannel.isOpen()) {
                serverChannel.close();
            }
        } catch (IOException e) {
            log.warn("Error closing ServerSocketChannel: {}", e.getMessage());
        }

        try {
            if (selector != null && selector.isOpen()) {
                for (SelectionKey key : selector.keys()) {
                    try {
                        key.cancel();
                        if (key.channel() != null && key.channel().isOpen()) {
                            key.channel().close();
                        }
                    } catch (IOException ignore) {
                    }
                }
                selector.close();
            }
        } catch (IOException e) {
            log.warn("Error closing Selector: {}", e.getMessage());
        }

        if (connectionRegistry != null) {
            connectionRegistry.closeAll();
        }

        log.info("Java NIO TCP Server stopped.");
    }

    public boolean isRunning() {
        return running.get();
    }

    public int getPort() {
        if (serverChannel != null && serverChannel.isOpen()) {
            return serverChannel.socket().getLocalPort();
        }
        return properties.getPort();
    }

    public ServerSocketChannel getServerChannel() {
        return serverChannel;
    }

    public Selector getSelector() {
        return selector;
    }
}
