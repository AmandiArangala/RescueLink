package com.rescuelink.tls;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLServerSocketFactory;
import javax.net.ssl.SSLSocket;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Member 2 - secure dispatch networking core.
 *
 * <p>Runs a JSSE {@link SSLServerSocket} on port 9443 (api-contract section 7).
 * Each ambulance simulator (Member 3) opens its own TLS connection and, as its
 * first frame, sends a <strong>registration frame</strong>: the ambulance id as
 * UTF-8 text with the shared 4-byte big-endian length prefix. The server keeps
 * one live connection <em>per ambulance id</em>, so when a dispatcher reserves
 * {@code AMB-02} the assignment is delivered to {@code AMB-02}'s own socket and
 * never leaks to another unit. After registration the server pushes assignment
 * payloads (length-prefixed UTF-8 JSON) on that connection; the simulator
 * acknowledges {@code DELIVERED} over the plain TCP control channel (port 9001,
 * owned by Members 1/3).</p>
 *
 * <p>If the keystore is missing the application still boots; secure delivery is
 * simply disabled and logged, so teammates can run the rest of the system.</p>
 */
@Component
public class TlsAssignmentServer {

    private static final Logger log = LoggerFactory.getLogger(TlsAssignmentServer.class);

    /** A slow or silent client must not hold the registration read open forever. */
    private static final int REGISTRATION_TIMEOUT_MS = 5_000;
    /** An ambulance id is short; anything larger is a malformed registration frame. */
    private static final int MAX_REGISTRATION_BYTES = 256;

    private final TlsProperties properties;

    private volatile boolean running;
    private volatile SSLServerSocket serverSocket;
    /** Live TLS connections keyed by the ambulance id sent in the registration frame. */
    private final Map<String, SSLSocket> connections = new ConcurrentHashMap<>();
    private Thread acceptThread;

    public TlsAssignmentServer(TlsProperties properties) {
        this.properties = properties;
    }

    @PostConstruct
    public void start() {
        try {
            SSLContext context = buildSslContext();
            SSLServerSocketFactory factory = context.getServerSocketFactory();
            serverSocket = (SSLServerSocket) factory.createServerSocket(properties.getPort());
            running = true;
            acceptThread = new Thread(this::acceptLoop, "tls-assignment-accept");
            acceptThread.setDaemon(true);
            acceptThread.start();
            log.info("TLS assignment server listening on port {} (keystore {})",
                    properties.getPort(), properties.getKeystorePath());
        } catch (Exception exception) {
            log.error("TLS assignment server failed to start on port {}: {}. "
                            + "Secure dispatch delivery is disabled. Generate the keystore with "
                            + "backend/certs/generate-keystore and restart.",
                    properties.getPort(), exception.getMessage());
        }
    }

    private SSLContext buildSslContext() throws Exception {
        Path keystorePath = Path.of(properties.getKeystorePath());
        if (!Files.exists(keystorePath)) {
            throw new IOException("TLS keystore not found at " + keystorePath.toAbsolutePath());
        }
        char[] password = properties.getKeystorePassword().toCharArray();
        KeyStore keyStore = KeyStore.getInstance("PKCS12");
        try (InputStream in = Files.newInputStream(keystorePath)) {
            keyStore.load(in, password);
        }
        KeyManagerFactory keyManagerFactory =
                KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        keyManagerFactory.init(keyStore, password);
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(keyManagerFactory.getKeyManagers(), null, null);
        return context;
    }

    private void acceptLoop() {
        while (running) {
            try {
                SSLSocket socket = (SSLSocket) serverSocket.accept();
                // Handshake + registration read off the accept thread, so one slow
                // simulator cannot delay other simulators from connecting.
                Thread worker = new Thread(() -> registerSimulator(socket), "tls-register");
                worker.setDaemon(true);
                worker.start();
            } catch (IOException exception) {
                if (running) {
                    log.warn("TLS accept error: {}", exception.getMessage());
                }
            }
        }
    }

    private void registerSimulator(SSLSocket socket) {
        String ambulanceId;
        try {
            socket.startHandshake();
            ambulanceId = readRegistration(socket);
        } catch (IOException exception) {
            log.warn("TLS client from {} did not register: {}",
                    socket.getRemoteSocketAddress(), exception.getMessage());
            closeQuietly(socket);
            return;
        }
        if (ambulanceId.isEmpty()) {
            log.warn("TLS client from {} sent an empty ambulance id; dropping connection",
                    socket.getRemoteSocketAddress());
            closeQuietly(socket);
            return;
        }
        SSLSocket previous = connections.put(ambulanceId, socket);
        if (previous != null && previous != socket) {
            closeQuietly(previous);
        }
        log.info("Ambulance {} connected over TLS from {}", ambulanceId, socket.getRemoteSocketAddress());
    }

    /** Reads the first length-prefixed frame and returns it as the registering ambulance id. */
    private String readRegistration(SSLSocket socket) throws IOException {
        socket.setSoTimeout(REGISTRATION_TIMEOUT_MS);
        InputStream in = socket.getInputStream();
        int length = ByteBuffer.wrap(readFully(in, Integer.BYTES)).getInt();
        if (length <= 0 || length > MAX_REGISTRATION_BYTES) {
            throw new IOException("Invalid registration frame length " + length);
        }
        String ambulanceId = new String(readFully(in, length), StandardCharsets.UTF_8).trim();
        socket.setSoTimeout(0);
        return ambulanceId;
    }

    private static byte[] readFully(InputStream in, int count) throws IOException {
        byte[] buffer = new byte[count];
        int read = 0;
        while (read < count) {
            int r = in.read(buffer, read, count - read);
            if (r < 0) {
                throw new IOException("Connection closed during frame read");
            }
            read += r;
        }
        return buffer;
    }

    /**
     * Sends one length-prefixed UTF-8 JSON frame to a specific ambulance's
     * connection.
     *
     * @return {@code true} if the frame was written, {@code false} if that
     *         ambulance has no live TLS connection or the write failed (the
     *         caller raises a delivery alert).
     */
    public boolean deliver(String ambulanceId, String json) {
        byte[] payload = json.getBytes(StandardCharsets.UTF_8);
        SSLSocket socket = connections.get(ambulanceId);
        if (!isLive(socket)) {
            log.warn("No TLS connection for ambulance {}; cannot deliver assignment payload", ambulanceId);
            return false;
        }
        try {
            // One writer per socket; different ambulances deliver concurrently.
            synchronized (socket) {
                OutputStream out = socket.getOutputStream();
                out.write(ByteBuffer.allocate(Integer.BYTES).putInt(payload.length).array());
                out.write(payload);
                out.flush();
            }
            return true;
        } catch (IOException exception) {
            log.warn("TLS delivery to {} failed: {}", ambulanceId, exception.getMessage());
            connections.remove(ambulanceId, socket);
            closeQuietly(socket);
            return false;
        }
    }

    /** True if at least one ambulance is connected over TLS. */
    public boolean isSimulatorConnected() {
        return connections.values().stream().anyMatch(TlsAssignmentServer::isLive);
    }

    /** True if the given ambulance currently has a live TLS connection. */
    public boolean isSimulatorConnected(String ambulanceId) {
        return isLive(connections.get(ambulanceId));
    }

    /** The port the server actually bound to (useful when configured with port 0). */
    public int getBoundPort() {
        SSLServerSocket socket = serverSocket;
        return socket != null ? socket.getLocalPort() : -1;
    }

    @PreDestroy
    public void stop() {
        running = false;
        connections.values().forEach(TlsAssignmentServer::closeQuietly);
        connections.clear();
        try {
            if (serverSocket != null) {
                serverSocket.close();
            }
        } catch (IOException ignored) {
            // shutting down
        }
    }

    private static boolean isLive(Socket socket) {
        return socket != null && socket.isConnected() && !socket.isClosed();
    }

    private static void closeQuietly(Socket socket) {
        if (socket != null) {
            try {
                socket.close();
            } catch (IOException ignored) {
                // best effort
            }
        }
    }
}
