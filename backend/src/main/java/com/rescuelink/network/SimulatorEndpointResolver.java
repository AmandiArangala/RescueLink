package com.rescuelink.network;

import com.rescuelink.concurrency.DispatchExecutors;
import com.rescuelink.config.TcpServerProperties;
import com.rescuelink.event.AmbulanceDisconnectedEvent;
import com.rescuelink.event.AmbulanceRegisteredEvent;
import com.rescuelink.tcpserver.AmbulanceConnectionRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.SocketAddress;
import java.net.SocketException;
import java.net.UnknownHostException;
import java.nio.channels.SocketChannel;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;

/**
 * Member 5 - resolves and logs simulator network endpoints with
 * {@link InetAddress} (api-contract section 7).
 *
 * <p>When a simulator registers over NIO TCP (HELLO), its remote address is
 * read from the {@link SocketChannel} and resolved: textual IP, IPv4/IPv6,
 * scope (loopback, link-local, private LAN, public), whether it is this same
 * machine, and a reverse-DNS host name. Reverse DNS can block for seconds, so
 * it runs on the dispatch worker pool, never on the NIO event-loop thread that
 * raised the event.</p>
 *
 * <p>At startup the server also resolves its own host name and LAN addresses
 * and logs where simulators on other machines should connect.</p>
 */
@Component
public class SimulatorEndpointResolver {

    private static final Logger log = LoggerFactory.getLogger(SimulatorEndpointResolver.class);

    private final AmbulanceConnectionRegistry connections;
    private final DispatchExecutors executors;
    private final TcpServerProperties tcpProperties;
    private final boolean reverseLookup;
    private final Map<String, SimulatorEndpoint> endpoints = new ConcurrentHashMap<>();

    public SimulatorEndpointResolver(AmbulanceConnectionRegistry connections,
                                     DispatchExecutors executors,
                                     TcpServerProperties tcpProperties,
                                     @Value("${rescuelink.simulator.reverse-dns:true}") boolean reverseLookup) {
        this.connections = connections;
        this.executors = executors;
        this.tcpProperties = tcpProperties;
        this.reverseLookup = reverseLookup;
    }

    /** Runs on the NIO thread: only read the address, resolve on a worker. */
    @EventListener
    public void onRegistered(AmbulanceRegisteredEvent event) {
        String ambulanceId = event.ambulanceId();
        Optional<InetSocketAddress> remote = connections.getChannel(ambulanceId)
                .flatMap(SimulatorEndpointResolver::remoteAddress);
        if (remote.isEmpty()) {
            log.warn("Simulator {} registered but its remote address is unavailable", ambulanceId);
            return;
        }
        try {
            executors.workers().execute(() -> record(resolve(ambulanceId, remote.get())));
        } catch (RejectedExecutionException shuttingDown) {
            log.debug("Not resolving {}: shutting down", ambulanceId);
        }
    }

    @EventListener
    public void onDisconnected(AmbulanceDisconnectedEvent event) {
        endpoints.computeIfPresent(event.ambulanceId(), (id, endpoint) -> endpoint.disconnected());
        log.info("Simulator {} disconnected", event.ambulanceId());
    }

    /** Log this server's own addresses so simulators on other machines know where to connect. */
    @EventListener(ApplicationReadyEvent.class)
    public void logServerAddresses() {
        ServerAddresses server = serverAddresses();
        log.info("Simulator TCP server: host {} on port {}; reachable at {}",
                server.hostName(), server.tcpPort(),
                server.addresses().isEmpty() ? "localhost only" : String.join(", ", server.addresses()));
    }

    /**
     * Resolve {@code remote} with InetAddress. Package-visible for tests.
     */
    SimulatorEndpoint resolve(String ambulanceId, InetSocketAddress remote) {
        InetAddress address = remote.getAddress();
        if (address == null) {
            // Unresolved socket address: resolve the host name now (forward DNS).
            try {
                address = InetAddress.getByName(remote.getHostString());
            } catch (UnknownHostException exception) {
                return new SimulatorEndpoint(ambulanceId, remote.getHostString(), remote.getHostString(),
                        remote.getPort(), "UNKNOWN", "UNRESOLVED", false, true, Instant.now());
            }
        }
        String ip = address.getHostAddress();
        String hostName = reverseLookup ? address.getCanonicalHostName() : ip;
        return new SimulatorEndpoint(
                ambulanceId,
                ip,
                hostName,
                remote.getPort(),
                address instanceof Inet4Address ? "IPv4" : "IPv6",
                scopeOf(address),
                isThisMachine(address),
                true,
                Instant.now());
    }

    /** Known simulator endpoints, connected ones first. */
    public List<SimulatorEndpoint> endpoints() {
        List<SimulatorEndpoint> list = new ArrayList<>(endpoints.values());
        list.sort(Comparator.comparing(SimulatorEndpoint::connected).reversed()
                .thenComparing(SimulatorEndpoint::ambulanceId));
        return list;
    }

    /** This server's host name and non-loopback IPv4/IPv6 addresses. */
    public ServerAddresses serverAddresses() {
        String hostName;
        try {
            hostName = InetAddress.getLocalHost().getHostName();
        } catch (UnknownHostException exception) {
            hostName = "localhost";
        }
        List<String> addresses = new ArrayList<>();
        try {
            for (NetworkInterface nic : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!nic.isUp() || nic.isLoopback() || nic.isVirtual()) {
                    continue;
                }
                for (InetAddress address : Collections.list(nic.getInetAddresses())) {
                    if (!address.isLinkLocalAddress()) {
                        addresses.add(address.getHostAddress());
                    }
                }
            }
        } catch (SocketException exception) {
            log.debug("Could not list network interfaces: {}", exception.getMessage());
        }
        addresses.sort(Comparator.comparing((String ip) -> ip.contains(":")).thenComparing(ip -> ip));
        return new ServerAddresses(hostName, addresses, tcpProperties.getPort());
    }

    private void record(SimulatorEndpoint endpoint) {
        endpoints.put(endpoint.ambulanceId(), endpoint);
        log.info("Simulator {} connected from {} ({}:{}, {}, {}{})",
                endpoint.ambulanceId(), endpoint.hostName(), endpoint.ipAddress(), endpoint.port(),
                endpoint.ipVersion(), endpoint.scope(), endpoint.sameMachine() ? ", this machine" : "");
    }

    static String scopeOf(InetAddress address) {
        if (address.isLoopbackAddress()) {
            return "LOOPBACK";
        }
        if (address.isLinkLocalAddress()) {
            return "LINK_LOCAL";
        }
        if (address.isSiteLocalAddress() || isUniqueLocalIpv6(address)) {
            return "PRIVATE";
        }
        return "PUBLIC";
    }

    /** IPv6 unique-local addresses (fc00::/7) are private, like 192.168.x.x. */
    private static boolean isUniqueLocalIpv6(InetAddress address) {
        byte[] bytes = address.getAddress();
        return bytes.length == 16 && (bytes[0] & 0xFE) == 0xFC;
    }

    private static boolean isThisMachine(InetAddress address) {
        if (address.isLoopbackAddress() || address.isAnyLocalAddress()) {
            return true;
        }
        try {
            return NetworkInterface.getByInetAddress(address) != null;
        } catch (SocketException exception) {
            return false;
        }
    }

    private static Optional<InetSocketAddress> remoteAddress(SocketChannel channel) {
        try {
            SocketAddress remote = channel.getRemoteAddress();
            return remote instanceof InetSocketAddress inet ? Optional.of(inet) : Optional.empty();
        } catch (IOException | RuntimeException exception) {
            return Optional.empty();
        }
    }

    /** This backend's own network identity. */
    public record ServerAddresses(String hostName, List<String> addresses, int tcpPort) {
    }
}
