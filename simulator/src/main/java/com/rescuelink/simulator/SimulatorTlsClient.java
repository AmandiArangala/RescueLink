package com.rescuelink.simulator;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * TLS client for the encrypted assignment channel (port 9443, Member 2's
 * {@code TlsAssignmentServer}). Connects, registers this ambulance id as the
 * first length-prefixed frame, then receives {@code ASSIGNMENT} frames. On an
 * assignment it marks the ambulance {@code ASSIGNED} and sends {@code DELIVERED}
 * back over the TCP control channel (api-contract sections 7 and 8).
 *
 * <p>The development certificate is self-signed, so this client trusts all
 * certificates - acceptable for the simulator, never for production.</p>
 */
public final class SimulatorTlsClient implements Runnable {

    private static final Logger LOG = Logger.getLogger(SimulatorTlsClient.class.getName());
    private static final long RECONNECT_DELAY_MS = 2_000;
    private static final int MAX_FRAME_BYTES = 1_000_000;

    private final String ambulanceId;
    private final String host;
    private final int port;
    private final SimulatorClient controlClient;
    private final ProtocolCodec codec = new ProtocolCodec();

    public SimulatorTlsClient(String ambulanceId, String host, int port, SimulatorClient controlClient) {
        this.ambulanceId = ambulanceId;
        this.host = host;
        this.port = port;
        this.controlClient = controlClient;
    }

    /** Start receiving assignments on a daemon thread; returns immediately. */
    public Thread start() {
        Thread thread = new Thread(this, "tls-" + ambulanceId);
        thread.setDaemon(true);
        thread.start();
        return thread;
    }

    @Override
    public void run() {
        while (!Thread.currentThread().isInterrupted()) {
            try {
                receiveAssignments();
            } catch (IOException exception) {
                LOG.log(Level.WARNING, "TLS channel for {0} lost: {1}",
                        new Object[]{ambulanceId, exception.getMessage()});
            }
            try {
                Thread.sleep(RECONNECT_DELAY_MS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private void receiveAssignments() throws IOException {
        try (SSLSocket socket = openTrustAllClient()) {
            socket.startHandshake();

            // Registration frame: ambulance id as UTF-8 with a 4-byte length prefix.
            byte[] id = ambulanceId.getBytes(StandardCharsets.UTF_8);
            DataOutputStream out = new DataOutputStream(socket.getOutputStream());
            out.writeInt(id.length);
            out.write(id);
            out.flush();
            LOG.log(Level.INFO, "TLS assignment channel open for {0} -> {1}:{2}",
                    new Object[]{ambulanceId, host, port});

            DataInputStream in = new DataInputStream(socket.getInputStream());
            while (!Thread.currentThread().isInterrupted()) {
                int length = in.readInt();
                if (length <= 0 || length > MAX_FRAME_BYTES) {
                    throw new IOException("Invalid assignment frame length " + length);
                }
                byte[] body = new byte[length];
                in.readFully(body);
                handleAssignment(codec.parseFrame(body));
            }
        }
    }

    private void handleAssignment(JsonNode message) {
        if (!"ASSIGNMENT".equals(ProtocolCodec.text(message, "type"))) {
            return;
        }
        Long assignmentId = ProtocolCodec.longValue(message, "assignmentId");
        if (assignmentId == null) {
            LOG.warning("TLS ASSIGNMENT missing assignmentId");
            return;
        }
        // Mark the shared state ASSIGNED so the operator's accept/decline is valid.
        controlClient.state().assign(assignmentId);

        // Acknowledge delivery on the TCP control channel, as the contract requires.
        ObjectNode ack = codec.baseMessage("DELIVERED", ambulanceId);
        ack.put("assignmentId", assignmentId);
        controlClient.sendOverControlChannel(ack);
        LOG.log(Level.INFO, "Assignment {0} received over TLS; DELIVERED sent over TCP", assignmentId);
    }

    private SSLSocket openTrustAllClient() throws IOException {
        try {
            TrustManager[] trustAll = {
                    new X509TrustManager() {
                        @Override
                        public void checkClientTrusted(X509Certificate[] chain, String authType) {
                        }

                        @Override
                        public void checkServerTrusted(X509Certificate[] chain, String authType) {
                        }

                        @Override
                        public X509Certificate[] getAcceptedIssuers() {
                            return new X509Certificate[0];
                        }
                    }
            };
            SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, trustAll, new SecureRandom());
            SSLSocket socket = (SSLSocket) context.getSocketFactory().createSocket();
            socket.connect(new InetSocketAddress(host, port), 3_000);
            return socket;
        } catch (IOException ioException) {
            throw ioException;
        } catch (Exception exception) {
            throw new IOException("Unable to open TLS channel: " + exception.getMessage(), exception);
        }
    }
}
