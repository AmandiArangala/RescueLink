package com.rescuelink.network;

import com.rescuelink.concurrency.DispatchExecutors;
import com.rescuelink.config.TcpServerProperties;
import com.rescuelink.event.AmbulanceDisconnectedEvent;
import com.rescuelink.event.AmbulanceRegisteredEvent;
import com.rescuelink.tcpserver.AmbulanceConnectionRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** InetAddress resolution of simulator endpoints. */
class SimulatorEndpointResolverTests {

    private DispatchExecutors executors;
    private AmbulanceConnectionRegistry registry;
    private SimulatorEndpointResolver resolver;

    @BeforeEach
    void setUp() {
        executors = new DispatchExecutors(2);
        registry = new AmbulanceConnectionRegistry();
        // Reverse DNS off: tests must not depend on the network's DNS server.
        resolver = new SimulatorEndpointResolver(registry, executors, new TcpServerProperties(), false);
    }

    @AfterEach
    void tearDown() throws InterruptedException {
        executors.shutdown();
    }

    private SimulatorEndpoint resolve(String ip) {
        return resolver.resolve("AMB-01", new InetSocketAddress(ip, 50123));
    }

    @Test
    void loopbackIpv4IsThisMachine() {
        SimulatorEndpoint endpoint = resolve("127.0.0.1");

        assertEquals("127.0.0.1", endpoint.ipAddress());
        assertEquals("IPv4", endpoint.ipVersion());
        assertEquals("LOOPBACK", endpoint.scope());
        assertEquals(50123, endpoint.port());
        assertTrue(endpoint.sameMachine());
        assertTrue(endpoint.connected());
    }

    @Test
    void privateLanAddressesAreClassified() {
        assertEquals("PRIVATE", resolve("192.168.1.23").scope());
        assertEquals("PRIVATE", resolve("10.0.0.5").scope());
        assertEquals("PRIVATE", resolve("172.16.4.2").scope());
    }

    @Test
    void publicAddressIsClassified() {
        assertEquals("PUBLIC", resolve("8.8.8.8").scope());
    }

    @Test
    void ipv6AddressesAreClassified() {
        SimulatorEndpoint loopback = resolve("::1");
        assertEquals("IPv6", loopback.ipVersion());
        assertEquals("LOOPBACK", loopback.scope());
        assertEquals("LINK_LOCAL", resolve("fe80::1").scope());
        assertEquals("PRIVATE", resolve("fd12:3456::1").scope());
    }

    @Test
    void withoutReverseDnsTheHostNameIsTheIp() {
        assertEquals("192.168.1.23", resolve("192.168.1.23").hostName());
    }

    @Test
    void registeredSimulatorIsResolvedFromItsSocketAndMarkedOnDisconnect() throws Exception {
        try (ServerSocketChannel server = ServerSocketChannel.open()) {
            server.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0));
            try (SocketChannel client = SocketChannel.open(server.getLocalAddress());
                 SocketChannel accepted = server.accept()) {
                registry.register("AMB-02", accepted);

                resolver.onRegistered(new AmbulanceRegisteredEvent("AMB-02"));

                SimulatorEndpoint endpoint = awaitEndpoint("AMB-02");
                assertEquals("LOOPBACK", endpoint.scope());
                assertEquals(((InetSocketAddress) client.getLocalAddress()).getPort(), endpoint.port());

                resolver.onDisconnected(new AmbulanceDisconnectedEvent("AMB-02"));
                assertFalse(resolver.endpoints().get(0).connected());
            }
        }
    }

    @Test
    void serverAddressesIncludeHostNameAndPort() {
        SimulatorEndpointResolver.ServerAddresses server = resolver.serverAddresses();

        assertNotNull(server.hostName());
        assertEquals(9001, server.tcpPort());
        server.addresses().forEach(ip -> assertFalse(ip.startsWith("127."), ip));
    }

    private SimulatorEndpoint awaitEndpoint(String ambulanceId) throws InterruptedException {
        for (int i = 0; i < 100; i++) {
            for (SimulatorEndpoint endpoint : resolver.endpoints()) {
                if (endpoint.ambulanceId().equals(ambulanceId)) {
                    return endpoint;
                }
            }
            Thread.sleep(20);
        }
        throw new AssertionError("endpoint for " + ambulanceId + " was never resolved");
    }
}
