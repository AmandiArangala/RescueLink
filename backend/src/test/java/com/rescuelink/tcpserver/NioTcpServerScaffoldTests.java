package com.rescuelink.tcpserver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.rescuelink.config.TcpServerProperties;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.channels.SelectionKey;
import java.nio.channels.SocketChannel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for NioTcpServer lifecycle management, binding, and graceful shutdown.
 */
class NioTcpServerScaffoldTests {

    private NioTcpServer server;
    private TcpServerProperties properties;
    private AmbulanceConnectionRegistry registry;

    @BeforeEach
    void setUp() {
        properties = new TcpServerProperties();
        properties.setPort(0); // Dynamic ephemeral port for collision-free testing
        properties.setHost("127.0.0.1");
        properties.setEnabled(true);

        registry = new AmbulanceConnectionRegistry();
        server = new NioTcpServer(properties, registry);
    }

    @AfterEach
    void tearDown() {
        if (server != null && server.isRunning()) {
            server.stop();
        }
    }

    @Test
    void startAndStop_shouldManageChannelAndSelectorLifecycle() throws IOException {
        assertFalse(server.isRunning());

        server.start();

        assertTrue(server.isRunning());
        assertTrue(server.getPort() > 0);
        assertNotNull(server.getServerChannel());
        assertTrue(server.getServerChannel().isOpen());
        assertNotNull(server.getSelector());
        assertTrue(server.getSelector().isOpen());

        server.stop();

        assertFalse(server.isRunning());
        assertFalse(server.getServerChannel().isOpen());
        assertFalse(server.getSelector().isOpen());
    }

    @Test
    void disabledServer_shouldNotBindOrStart() throws IOException {
        properties.setEnabled(false);

        server.start();

        assertFalse(server.isRunning());
    }

    @Test
    void acceptConnection_shouldConfigureNonBlockingAndAttachConnectionAttachment() throws Exception {
        server.start();

        int port = server.getPort();
        try (SocketChannel clientChannel = SocketChannel.open()) {
            clientChannel.connect(new InetSocketAddress("127.0.0.1", port));
            assertTrue(clientChannel.isConnected());

            // Give the selector event loop a brief moment to process OP_ACCEPT
            Thread.sleep(100);

            // Verify a key was registered with OP_READ and ConnectionAttachment
            boolean foundClientKey = false;
            for (SelectionKey key : server.getSelector().keys()) {
                if (key.channel() instanceof SocketChannel && key.isValid()) {
                    assertEquals(SelectionKey.OP_READ, key.interestOps());
                    assertNotNull(key.attachment());
                    assertTrue(key.attachment() instanceof ConnectionAttachment);
                    foundClientKey = true;
                }
            }

            assertTrue(foundClientKey, "Selector should contain registered client SocketChannel with ConnectionAttachment");
        }
    }
}
