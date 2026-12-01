package com.rescuelink.simulator;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Sends a UDP heartbeat for one ambulance every few seconds so Member 4's
 * heartbeat monitor marks it Reachable. Wire format (api-contract section 7):
 * {@code HB|<ambulanceId>|<sequence>|<epochMs>} to the backend UDP port
 * (default 9002).
 *
 * <p>Without a heartbeat the whole fleet stays Unreachable and the dispatcher
 * cannot assign anyone, so the simulator sends one continuously while it runs,
 * independently of the TCP control connection.</p>
 */
public final class HeartbeatSender implements Runnable {

    private static final Logger LOG = Logger.getLogger(HeartbeatSender.class.getName());
    private static final long INTERVAL_MS = 5_000;

    private final String ambulanceId;
    private final String host;
    private final int port;

    public HeartbeatSender(String ambulanceId, String host, int port) {
        this.ambulanceId = ambulanceId;
        this.host = host;
        this.port = port;
    }

    /** Start sending heartbeats on a daemon thread; returns immediately. */
    public Thread start() {
        Thread thread = new Thread(this, "heartbeat-" + ambulanceId);
        thread.setDaemon(true);
        thread.start();
        return thread;
    }

    @Override
    public void run() {
        try (DatagramSocket socket = new DatagramSocket()) {
            InetAddress address = InetAddress.getByName(host);
            long sequence = 0;
            LOG.log(Level.INFO, "Heartbeat sender for {0} -> {1}:{2}",
                    new Object[]{ambulanceId, host, port});
            while (!Thread.currentThread().isInterrupted()) {
                String message = "HB|" + ambulanceId + "|" + sequence + "|" + Instant.now().toEpochMilli();
                byte[] bytes = message.getBytes(StandardCharsets.UTF_8);
                socket.send(new DatagramPacket(bytes, bytes.length, address, port));
                sequence++;
                Thread.sleep(INTERVAL_MS);
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        } catch (Exception exception) {
            LOG.log(Level.WARNING, "Heartbeat sender for {0} stopped: {1}",
                    new Object[]{ambulanceId, exception.getMessage()});
        }
    }
}
