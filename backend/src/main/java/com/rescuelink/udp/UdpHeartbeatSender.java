package com.rescuelink.udp;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.DatagramChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Scanner;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Member 4 - standalone, reusable UDP heartbeat sender using {@link DatagramChannel}.
 *
 * <p>Member 3's ambulance simulator can instantiate this class directly and call
 * {@link #sendHeartbeat(String)} or {@link #startPeriodic(List)}. It can also be
 * run standalone from the command line while Member 3's simulator is in progress:</p>
 * <pre>
 *   .\mvnw.cmd -q compile exec:java -Dexec.mainClass="com.rescuelink.udp.UdpHeartbeatSender" -Dexec.args="AMB-01 AMB-02"
 * </pre>
 */
public class UdpHeartbeatSender implements AutoCloseable {

    private final InetSocketAddress target;
    private final long intervalMs;
    private final DatagramChannel channel;
    private final Map<String, AtomicLong> sequences = new ConcurrentHashMap<>();
    private ScheduledExecutorService scheduler;

    public UdpHeartbeatSender(String host, int port, long intervalMs) throws IOException {
        this.target = new InetSocketAddress(host, port);
        this.intervalMs = intervalMs;
        this.channel = DatagramChannel.open();
    }

    /**
     * Sends a single {@code HB|<ambulanceId>|<sequence>|<epochMs>} datagram and
     * returns the sequence number used.
     */
    public long sendHeartbeat(String ambulanceId) throws IOException {
        long seq = sequences.computeIfAbsent(ambulanceId, ignored -> new AtomicLong(0))
                .incrementAndGet();
        long timestamp = System.currentTimeMillis();
        String payload = new HeartbeatMessage(ambulanceId, seq, timestamp).format();
        ByteBuffer buffer = ByteBuffer.wrap(payload.getBytes(StandardCharsets.UTF_8));
        channel.send(buffer, target);
        return seq;
    }

    /**
     * Starts sending heartbeats for every ambulance ID in {@code ambulanceIds}
     * immediately and then every {@code intervalMs} milliseconds.
     */
    public synchronized void startPeriodic(List<String> ambulanceIds) {
        if (scheduler != null) {
            throw new IllegalStateException("Periodic sender is already running");
        }
        List<String> ids = List.copyOf(ambulanceIds);
        scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread thread = new Thread(r, "udp-heartbeat-sender");
            thread.setDaemon(true);
            return thread;
        });
        scheduler.scheduleAtFixedRate(() -> {
            for (String id : ids) {
                try {
                    long seq = sendHeartbeat(id);
                    System.out.printf("Sent HB|%s|%d|%d -> %s:%d%n",
                            id, seq, System.currentTimeMillis(), target.getHostString(), target.getPort());
                } catch (IOException ex) {
                    System.err.printf("Failed to send heartbeat for %s: %s%n", id, ex.getMessage());
                }
            }
        }, 0L, intervalMs, TimeUnit.MILLISECONDS);
    }

    @Override
    public synchronized void close() throws IOException {
        if (scheduler != null) {
            scheduler.shutdownNow();
            scheduler = null;
        }
        channel.close();
    }

    public static void main(String[] args) throws Exception {
        String host = "localhost";
        int port = 9002;
        long intervalMs = 5000L;
        List<String> ambulanceIds = new ArrayList<>();

        for (String arg : args) {
            if (arg.startsWith("--host=")) {
                host = arg.substring("--host=".length());
            } else if (arg.startsWith("--port=")) {
                port = Integer.parseInt(arg.substring("--port=".length()));
            } else if (arg.startsWith("--interval=")) {
                intervalMs = Long.parseLong(arg.substring("--interval=".length()));
            } else if (!arg.isBlank()) {
                ambulanceIds.add(arg.trim());
            }
        }

        Scanner scanner = new Scanner(System.in, StandardCharsets.UTF_8);
        if (ambulanceIds.isEmpty()) {
            System.out.print("Enter ambulance IDs (comma or space separated, e.g. AMB-01 AMB-02): ");
            if (scanner.hasNextLine()) {
                String line = scanner.nextLine();
                Arrays.stream(line.split("[,\\s]+"))
                        .map(String::trim)
                        .filter(s -> !s.isEmpty())
                        .forEach(ambulanceIds::add);
            }
        }

        if (ambulanceIds.isEmpty()) {
            System.err.println("No ambulance IDs provided. Exiting.");
            return;
        }

        try (UdpHeartbeatSender sender = new UdpHeartbeatSender(host, port, intervalMs)) {
            System.out.printf("Sending UDP heartbeats every %d ms to %s:%d for %s. Press Enter or Ctrl+C to stop.%n",
                    intervalMs, host, port, ambulanceIds);
            sender.startPeriodic(ambulanceIds);
            if (scanner.hasNextLine()) {
                scanner.nextLine();
            } else {
                Thread.currentThread().join();
            }
        }
    }
}

