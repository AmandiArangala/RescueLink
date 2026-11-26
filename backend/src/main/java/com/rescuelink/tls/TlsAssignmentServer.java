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

/**
 * Member 2 - secure dispatch networking core.
 *
 * <p>Runs a JSSE {@link SSLServerSocket} on port 9443 (api-contract section 7).
 * The ambulance simulator (Member 3) opens one TLS connection to this server;
 * when a dispatcher reserves an ambulance, {@link #deliver(String)} pushes the
 * encrypted assignment payload over that connection using the shared framing:
 * a 4-byte big-endian length prefix followed by UTF-8 JSON. The simulator then
 * acknowledges {@code DELIVERED} back over the plain TCP control channel
 * (port 9001, owned by Members 1/3).</p>
 *
 * <p>If the keystore is missing the application still boots; secure delivery is
 * simply disabled and logged, so teammates can run the rest of the system.</p>
 */
@Component
public class TlsAssignmentServer {

    private static final Logger log = LoggerFactory.getLogger(TlsAssignmentServer.class);

    private final TlsProperties properties;

    private volatile boolean running;
    private volatile SSLServerSocket serverSocket;
    private volatile SSLSocket simulatorSocket;
    private final Object writeLock = new Object();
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
                socket.startHandshake();
                registerSimulator(socket);
            } catch (IOException exception) {
                if (running) {
                    log.warn("TLS accept error: {}", exception.getMessage());
                }
            }
        }
    }

    private void registerSimulator(SSLSocket socket) {
        synchronized (writeLock) {
            closeQuietly(simulatorSocket);
            simulatorSocket = socket;
        }
        log.info("Simulator connected over TLS from {}", socket.getRemoteSocketAddress());
    }

    /**
     * Sends one length-prefixed UTF-8 JSON frame to the connected simulator.
     *
     * @return {@code true} if the frame was written, {@code false} if no simulator
     *         is connected or the write failed (the caller raises a delivery alert).
     */
    public boolean deliver(String json) {
        byte[] payload = json.getBytes(StandardCharsets.UTF_8);
        synchronized (writeLock) {
            SSLSocket socket = simulatorSocket;
            if (!isLive(socket)) {
                log.warn("No simulator connected over TLS; cannot deliver assignment payload");
                return false;
            }
            try {
                OutputStream out = socket.getOutputStream();
                out.write(ByteBuffer.allocate(Integer.BYTES).putInt(payload.length).array());
                out.write(payload);
                out.flush();
                return true;
            } catch (IOException exception) {
                log.warn("TLS delivery failed: {}", exception.getMessage());
                closeQuietly(socket);
                simulatorSocket = null;
                return false;
            }
        }
    }

    public boolean isSimulatorConnected() {
        return isLive(simulatorSocket);
    }

    /** The port the server actually bound to (useful when configured with port 0). */
    public int getBoundPort() {
        SSLServerSocket socket = serverSocket;
        return socket != null ? socket.getLocalPort() : -1;
    }

    @PreDestroy
    public void stop() {
        running = false;
        closeQuietly(simulatorSocket);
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
