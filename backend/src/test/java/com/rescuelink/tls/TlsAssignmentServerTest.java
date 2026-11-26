package com.rescuelink.tls;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import java.io.DataInputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.cert.X509Certificate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Member 2 - proves the TLS assignment channel works end to end without the
 * database or Spring context: start the {@link TlsAssignmentServer}, connect a
 * TLS client, and confirm a length-prefixed JSON frame is delivered intact.
 */
class TlsAssignmentServerTest {

    private TlsAssignmentServer server;

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop();
        }
    }

    @Test
    void deliversLengthPrefixedFrameOverTls() throws Exception {
        // Bind to an ephemeral port using the committed development keystore.
        TlsProperties properties = new TlsProperties() {
            @Override
            public int getPort() {
                return 0;
            }

            @Override
            public String getKeystorePath() {
                return "certs/rescuelink-tls.p12";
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

        String payload = "{\"type\":\"ASSIGNMENT\",\"assignmentId\":7,\"ambulanceId\":\"AMB-02\"}";

        try (SSLSocket client = openTrustAllClient(port)) {
            client.startHandshake();
            waitUntilSimulatorConnected();

            assertTrue(server.deliver(payload), "deliver should succeed with a connected client");

            DataInputStream in = new DataInputStream(client.getInputStream());
            int length = in.readInt();
            byte[] body = new byte[length];
            in.readFully(body);

            assertEquals(payload, new String(body, StandardCharsets.UTF_8));
        }
    }

    private void waitUntilSimulatorConnected() throws InterruptedException {
        long deadline = System.currentTimeMillis() + 2000;
        while (!server.isSimulatorConnected() && System.currentTimeMillis() < deadline) {
            Thread.sleep(20);
        }
        assertTrue(server.isSimulatorConnected(), "server should register the TLS client");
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
