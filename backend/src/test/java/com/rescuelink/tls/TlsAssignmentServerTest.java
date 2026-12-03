package com.rescuelink.tls;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.cert.X509Certificate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Member 2 - proves the TLS assignment channel works end to end without the
 * database or Spring context: start the {@link TlsAssignmentServer}, connect a
 * TLS client that registers an ambulance id, and confirm a length-prefixed JSON
 * frame is routed to that ambulance's connection (and not to any other).
 */
class TlsAssignmentServerTest {

    private static final Path KEYSTORE = Path.of("certs/rescuelink-tls.p12");

    private TlsAssignmentServer server;

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop();
        }
    }

    @Test
    void deliversLengthPrefixedFrameToTheRegisteredAmbulance() throws Exception {
        // Keys stay out of version control; run only when a dev keystore exists
        // (generate it with certs/generate-keystore). Otherwise skip, not fail.
        assumeTrue(Files.exists(KEYSTORE),
                "TLS keystore not generated (certs/generate-keystore); skipping secure-delivery test");

        TlsProperties properties = new TlsProperties() {
            @Override
            public int getPort() {
                return 0;
            }

            @Override
            public String getKeystorePath() {
                return KEYSTORE.toString();
            }

            @Override
            public String getKeystorePassword() {
                return "changeit";
            }
        };
        server = new TlsAssignmentServer(properties);
        server.start();

        int port = server.getBoundPort();
        assertTrue(port > 0, "server should bind to an ephemeral port");

        String ambulanceId = "AMB-02";
        String payload = "{\"type\":\"ASSIGNMENT\",\"assignmentId\":7,\"ambulanceId\":\"AMB-02\"}";

        try (SSLSocket client = openTrustAllClient(port)) {
            client.startHandshake();
            // First frame registers this connection as AMB-02.
            writeFrame(client, ambulanceId.getBytes(StandardCharsets.UTF_8));
            waitUntilConnected(ambulanceId);

            assertTrue(server.deliver(ambulanceId, payload),
                    "deliver should succeed for the registered ambulance");
            assertFalse(server.deliver("AMB-99", payload),
                    "deliver to an unregistered ambulance should fail, not leak to AMB-02");

            DataInputStream in = new DataInputStream(client.getInputStream());
            int length = in.readInt();
            byte[] body = new byte[length];
            in.readFully(body);

            assertEquals(payload, new String(body, StandardCharsets.UTF_8));
        }
    }

    private void writeFrame(SSLSocket socket, byte[] data) throws IOException {
        DataOutputStream out = new DataOutputStream(socket.getOutputStream());
        out.writeInt(data.length);
        out.write(data);
        out.flush();
    }

    private void waitUntilConnected(String ambulanceId) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 2000;
        while (!server.isSimulatorConnected(ambulanceId) && System.currentTimeMillis() < deadline) {
            Thread.sleep(20);
        }
        assertTrue(server.isSimulatorConnected(ambulanceId),
                "server should register the TLS client as " + ambulanceId);
    }

    private static SSLSocket openTrustAllClient(int port) throws Exception {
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
        context.init(null, trustAll, new java.security.SecureRandom());
        SSLSocketFactory factory = context.getSocketFactory();
        SSLSocket socket = (SSLSocket) factory.createSocket();
        socket.connect(new InetSocketAddress("127.0.0.1", port), 2000);
        return socket;
    }
}
