package com.rescuelink.tcpserver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.rescuelink.config.TcpServerProperties;
import com.rescuelink.event.AmbulanceDisconnectedEvent;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SelectionKey;
import java.nio.channels.SocketChannel;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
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

    @Test
    void readFramedMessage_shouldDecodeIncomingFrame() throws Exception {
        List<String> receivedMessages = new CopyOnWriteArrayList<>();

        server = new NioTcpServer(properties, registry) {
            @Override
            protected void dispatchMessage(SocketChannel channel, ConnectionAttachment attachment, String message) {
                receivedMessages.add(message);
            }
        };
        server.start();

        int port = server.getPort();
        try (SocketChannel clientChannel = SocketChannel.open()) {
            clientChannel.connect(new InetSocketAddress("127.0.0.1", port));
            assertTrue(clientChannel.isConnected());

            String jsonPayload = "{\"type\":\"HELLO\",\"ambulanceId\":\"AMB-01\"}";
            ByteBuffer frame = ConnectionAttachment.encodeFrame(jsonPayload);
            clientChannel.write(frame);

            // Wait briefly for the selector loop to read and decode
            for (int i = 0; i < 20 && receivedMessages.isEmpty(); i++) {
                Thread.sleep(50);
            }

            assertEquals(1, receivedMessages.size());
            assertEquals(jsonPayload, receivedMessages.get(0));
        }
    }

    @Test
    void clientDisconnect_shouldCleanUpChannel() throws Exception {
        server.start();

        int port = server.getPort();
        SocketChannel clientChannel = SocketChannel.open();
        clientChannel.connect(new InetSocketAddress("127.0.0.1", port));
        assertTrue(clientChannel.isConnected());

        Thread.sleep(100);

        // Close client socket to simulate EOF
        clientChannel.close();

        // Wait briefly for selector to process EOF
        Thread.sleep(150);

        // Verify client channel is closed and no valid client keys remain
        long activeClientKeys = 0;
        for (SelectionKey key : server.getSelector().keys()) {
            if (key.channel() instanceof SocketChannel && key.isValid()) {
                activeClientKeys++;
            }
        }
        assertEquals(0, activeClientKeys);
    }

    @Test
    void sendFramedMessage_shouldTransmitFramedPayloadToClient() throws Exception {
        server.start();

        int port = server.getPort();
        try (SocketChannel clientChannel = SocketChannel.open()) {
            clientChannel.connect(new InetSocketAddress("127.0.0.1", port));
            assertTrue(clientChannel.isConnected());

            // Register ambulance via HELLO
            String helloMsg = "{\"type\":\"HELLO\",\"ambulanceId\":\"AMB-01\"}";
            clientChannel.write(ConnectionAttachment.encodeFrame(helloMsg));

            // Wait briefly for registration
            for (int i = 0; i < 20 && !registry.isConnected("AMB-01"); i++) {
                Thread.sleep(50);
            }
            assertTrue(registry.isConnected("AMB-01"));

            // Server sends framed outbound command to AMB-01
            String outboundCommand = "{\"type\":\"APPLY_STATUS\",\"action\":\"MISSION_COMPLETED\"}";
            boolean sent = server.sendFramedMessage("AMB-01", outboundCommand);
            assertTrue(sent);

            // Client receives and decodes the framed message
            ByteBuffer headerBuf = ByteBuffer.allocate(4);
            while (headerBuf.hasRemaining()) {
                clientChannel.read(headerBuf);
            }
            headerBuf.flip();
            int frameLen = headerBuf.getInt();
            assertEquals(outboundCommand.getBytes(java.nio.charset.StandardCharsets.UTF_8).length, frameLen);

            ByteBuffer payloadBuf = ByteBuffer.allocate(frameLen);
            while (payloadBuf.hasRemaining()) {
                clientChannel.read(payloadBuf);
            }
            payloadBuf.flip();
            String receivedPayload = new String(payloadBuf.array(), java.nio.charset.StandardCharsets.UTF_8);
            assertEquals(outboundCommand, receivedPayload);
        }
    }

    @Test
    void sendFramedMessage_unconnectedAmbulance_shouldReturnFalse() throws Exception {
        server.start();

        boolean sent = server.sendFramedMessage("AMB-NONEXISTENT", "{\"test\":true}");
        assertFalse(sent);
    }

    @Test
    void clientDisconnect_withRegisteredAmbulance_shouldPublishDisconnectedEventAndCleanUp() throws Exception {
        org.springframework.context.ApplicationEventPublisher mockPublisher = mock(org.springframework.context.ApplicationEventPublisher.class);
        server = new NioTcpServer(
                properties,
                registry,
                new TcpMessageDispatcher(new com.fasterxml.jackson.databind.ObjectMapper(), registry, mockPublisher),
                mockPublisher
        );
        server.start();

        int port = server.getPort();
        SocketChannel clientChannel = SocketChannel.open();
        clientChannel.connect(new InetSocketAddress("127.0.0.1", port));
        assertTrue(clientChannel.isConnected());

        // Register AMB-09
        String helloMsg = "{\"type\":\"HELLO\",\"ambulanceId\":\"AMB-09\"}";
        clientChannel.write(ConnectionAttachment.encodeFrame(helloMsg));

        for (int i = 0; i < 20 && !registry.isConnected("AMB-09"); i++) {
            Thread.sleep(50);
        }
        assertTrue(registry.isConnected("AMB-09"));

        // Close socket
        clientChannel.close();

        // Wait briefly for disconnect processing
        for (int i = 0; i < 20 && registry.isConnected("AMB-09"); i++) {
            Thread.sleep(50);
        }
        assertFalse(registry.isConnected("AMB-09"));
        verify(mockPublisher).publishEvent(new AmbulanceDisconnectedEvent("AMB-09"));
    }
}
