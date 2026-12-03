package com.rescuelink.udp;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.DatagramChannel;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.Optional;

/**
 * Member 4 - Java NIO {@link DatagramChannel} receiver listening on UDP port 9002.
 * Parses {@code HB|ambulanceId|sequence|timestamp} datagrams and forwards valid
 * heartbeats to {@link HeartbeatMonitorService}.
 */
@Component
public class UdpHeartbeatReceiver implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(UdpHeartbeatReceiver.class);
    private static final int BUFFER_SIZE = 512;

    private final UdpProperties udpProperties;
    private final HeartbeatMonitorService monitorService;

    private DatagramChannel channel;
    private Selector selector;
    private Thread workerThread;
    private volatile boolean running;
    private volatile int boundPort = -1;

    public UdpHeartbeatReceiver(UdpProperties udpProperties, HeartbeatMonitorService monitorService) {
        this.udpProperties = udpProperties;
        this.monitorService = monitorService;
    }

    @Override
    public void start() {
        if (!udpProperties.isEnabled() || running) {
            return;
        }
        try {
            selector = Selector.open();
            channel = DatagramChannel.open();
            channel.configureBlocking(false);
            channel.bind(new InetSocketAddress(udpProperties.getPort()));
            channel.register(selector, SelectionKey.OP_READ);
            boundPort = ((InetSocketAddress) channel.getLocalAddress()).getPort();
            running = true;

            workerThread = new Thread(this::receiveLoop, "udp-heartbeat-receiver");
            workerThread.setDaemon(true);
            workerThread.start();
            log.info("UDP heartbeat receiver listening on port {}", boundPort);
        } catch (IOException ex) {
            closeResources();
            throw new IllegalStateException("Failed to start UDP heartbeat receiver on port "
                    + udpProperties.getPort(), ex);
        }
    }

    private void receiveLoop() {
        ByteBuffer buffer = ByteBuffer.allocate(BUFFER_SIZE);
        while (running) {
            try {
                if (selector.select(1000) == 0) {
                    continue;
                }
                Iterator<SelectionKey> keys = selector.selectedKeys().iterator();
                while (keys.hasNext()) {
                    SelectionKey key = keys.next();
                    keys.remove();
                    if (!key.isValid() || !key.isReadable()) {
                        continue;
                    }
                    buffer.clear();
                    SocketAddress sender = channel.receive(buffer);
                    if (sender == null) {
                        continue;
                    }
                    buffer.flip();
                    String payload = StandardCharsets.UTF_8.decode(buffer).toString();
                    Optional<HeartbeatMessage> parsed = HeartbeatMessage.parse(payload);
                    if (parsed.isEmpty()) {
                        log.debug("Ignoring malformed UDP heartbeat from {}: '{}'", sender, payload);
                        continue;
                    }
                    monitorService.handleHeartbeat(parsed.get());
                }
            } catch (Exception ex) {
                if (running) {
                    log.warn("Error receiving UDP heartbeat packet: {}", ex.getMessage());
                }
            }
        }
    }

    public int getBoundPort() {
        return boundPort;
    }

    @Override
    public void stop() {
        running = false;
        if (selector != null) {
            selector.wakeup();
        }
        if (workerThread != null) {
            try {
                workerThread.join(2000);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            workerThread = null;
        }
        closeResources();
        boundPort = -1;
        log.info("UDP heartbeat receiver stopped");
    }

    private void closeResources() {
        if (channel != null) {
            try {
                channel.close();
            } catch (IOException ignored) {
            }
            channel = null;
        }
        if (selector != null) {
            try {
                selector.close();
            } catch (IOException ignored) {
            }
            selector = null;
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }
}

