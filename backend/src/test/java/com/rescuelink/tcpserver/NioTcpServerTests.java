package com.rescuelink.tcpserver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rescuelink.config.TcpServerProperties;
import com.rescuelink.event.ActionConfirmedEvent;
import com.rescuelink.event.AmbulanceDisconnectedEvent;
import com.rescuelink.event.AmbulanceRegisteredEvent;
import com.rescuelink.event.AssignmentDeliveredEvent;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

/**
 * Automated end-to-end integration tests for the Java NIO TCP Server on port 9001 (or ephemeral port).
 * Verifies non-blocking connection acceptance, 4-byte length-prefixed framing,
 * simulator HELLO registration, inbound ACKs, outbound commands, and graceful disconnection.
 * Matches docs/api-contract.md (Section 7: Simulator networking).
 */
class NioTcpServerTests {

    private NioTcpServer server;
    private TcpServerProperties properties;
    private AmbulanceConnectionRegistry registry;
    private ApplicationEventPublisher eventPublisher;

    @BeforeEach
    void setUp() throws IOException {
        properties = new TcpServerProperties();
        properties.setPort(0); // Dynamic ephemeral port for collision-free tests
        properties.setHost("127.0.0.1");
        properties.setEnabled(true);

        registry = new AmbulanceConnectionRegistry();
        eventPublisher = mock(ApplicationEventPublisher.class);
        TcpMessageDispatcher dispatcher = new TcpMessageDispatcher(new ObjectMapper(), registry, eventPublisher);

        server = new NioTcpServer(properties, registry, dispatcher, eventPublisher);
        server.start();
    }

    @AfterEach
    void tearDown() {
        if (server != null && server.isRunning()) {
            server.stop();
        }
    }

    /**
     * Helper to read a complete 4-byte length-prefixed frame from a client SocketChannel.
     */
    private String readFramedMessage(SocketChannel channel) throws IOException {
        ByteBuffer headerBuf = ByteBuffer.allocate(4);
        while (headerBuf.hasRemaining()) {
            int read = channel.read(headerBuf);
            if (read == -1) {
                throw new IOException("Unexpected EOF while reading frame length");
            }
        }
        headerBuf.flip();
        int length = headerBuf.getInt();

        ByteBuffer payloadBuf = ByteBuffer.allocate(length);
        while (payloadBuf.hasRemaining()) {
            int read = channel.read(payloadBuf);
            if (read == -1) {
                throw new IOException("Unexpected EOF while reading frame payload");
            }
        }
        payloadBuf.flip();
        return new String(payloadBuf.array(), StandardCharsets.UTF_8);
    }

    @Test
    void endToEnd_helloRegistrationAndOutboundCommand() throws Exception {
        int serverPort = server.getPort();

        try (SocketChannel client = SocketChannel.open()) {
            client.connect(new InetSocketAddress("127.0.0.1", serverPort));
            assertTrue(client.isConnected());

            // 1. Client registers as AMB-01 via HELLO
            String helloMsg = "{\"type\":\"HELLO\",\"ambulanceId\":\"AMB-01\"}";
            client.write(ConnectionAttachment.encodeFrame(helloMsg));

            // Await registration in server registry
            for (int i = 0; i < 20 && !registry.isConnected("AMB-01"); i++) {
                Thread.sleep(50);
            }
            assertTrue(registry.isConnected("AMB-01"));
            verify(eventPublisher, atLeastOnce()).publishEvent(new AmbulanceRegisteredEvent("AMB-01"));

            // 2. Server sends outbound framed command to AMB-01
            String outboundCommand = "{\"type\":\"APPLY_DECISION\",\"actionId\":\"ACT-100\",\"assignmentId\":10,\"decision\":\"ACCEPT\"}";
            boolean sent = server.sendFramedMessage("AMB-01", outboundCommand);
            assertTrue(sent);

            // 3. Client receives and decodes framed command
            String received = readFramedMessage(client);
            assertEquals(outboundCommand, received);
        }
    }

    @Test
    void endToEnd_inboundDeliveredAndConfirmAcks() throws Exception {
        int serverPort = server.getPort();

        try (SocketChannel client = SocketChannel.open()) {
            client.connect(new InetSocketAddress("127.0.0.1", serverPort));
            assertTrue(client.isConnected());

            // Register
            client.write(ConnectionAttachment.encodeFrame("{\"type\":\"HELLO\",\"ambulanceId\":\"AMB-02\"}"));
            for (int i = 0; i < 20 && !registry.isConnected("AMB-02"); i++) {
                Thread.sleep(50);
            }
            assertTrue(registry.isConnected("AMB-02"));

            // Send DELIVERED ACK
            String deliveredJson = "{\"type\":\"DELIVERED\",\"assignmentId\":77,\"ambulanceId\":\"AMB-02\"}";
            client.write(ConnectionAttachment.encodeFrame(deliveredJson));

            // Send CONFIRM ACK
            String confirmJson = "{\"type\":\"CONFIRM\",\"actionId\":\"ACT-555\",\"status\":\"ACCEPTED\",\"assignmentId\":77,\"ambulanceId\":\"AMB-02\"}";
            client.write(ConnectionAttachment.encodeFrame(confirmJson));

            Thread.sleep(150);

            verify(eventPublisher).publishEvent(new AssignmentDeliveredEvent(77L, "AMB-02"));
            verify(eventPublisher).publishEvent(new ActionConfirmedEvent("ACT-555", "ACCEPTED", 77L, "AMB-02"));
        }
    }

    @Test
    void endToEnd_multipleSimulatorsAndCleanDisconnect() throws Exception {
        int serverPort = server.getPort();

        SocketChannel client1 = SocketChannel.open(new InetSocketAddress("127.0.0.1", serverPort));
        SocketChannel client2 = SocketChannel.open(new InetSocketAddress("127.0.0.1", serverPort));

        try {
            // Register both clients
            client1.write(ConnectionAttachment.encodeFrame("{\"type\":\"HELLO\",\"ambulanceId\":\"AMB-01\"}"));
            client2.write(ConnectionAttachment.encodeFrame("{\"type\":\"HELLO\",\"ambulanceId\":\"AMB-02\"}"));

            for (int i = 0; i < 20 && registry.getActiveConnectionCount() < 2; i++) {
                Thread.sleep(50);
            }
            assertEquals(2, registry.getActiveConnectionCount());
            assertTrue(registry.isConnected("AMB-01"));
            assertTrue(registry.isConnected("AMB-02"));

            // Disconnect client 1
            client1.close();

            for (int i = 0; i < 20 && registry.isConnected("AMB-01"); i++) {
                Thread.sleep(50);
            }
            assertFalse(registry.isConnected("AMB-01"));
            assertTrue(registry.isConnected("AMB-02"));
            assertEquals(1, registry.getActiveConnectionCount());
            // The registry entry goes first and the event is published just after it,
            // on the selector thread: wait for it instead of checking immediately.
            verify(eventPublisher, timeout(1000)).publishEvent(new AmbulanceDisconnectedEvent("AMB-01"));

            // Client 2 remains functional
            String cmd = "{\"type\":\"APPLY_STATUS\",\"action\":\"AT_HOSPITAL\"}";
            assertTrue(server.sendFramedMessage("AMB-02", cmd));
            assertEquals(cmd, readFramedMessage(client2));

        } finally {
            if (client1.isOpen()) client1.close();
            if (client2.isOpen()) client2.close();
        }

        for (int i = 0; i < 20 && registry.getActiveConnectionCount() > 0; i++) {
            Thread.sleep(50);
        }
        assertEquals(0, registry.getActiveConnectionCount());
    }
}
