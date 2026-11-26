package com.rescuelink.network;

import java.time.Instant;

/**
 * Where a simulator connected from, as resolved with {@link java.net.InetAddress}.
 *
 * @param ambulanceId    unit that sent HELLO, e.g. {@code AMB-02}
 * @param ipAddress      textual IP of the remote end, e.g. {@code 192.168.1.23}
 * @param hostName       reverse-DNS name, or the IP when no name is found
 * @param port           remote TCP port
 * @param ipVersion      {@code IPv4} or {@code IPv6}
 * @param scope          {@code LOOPBACK}, {@code LINK_LOCAL}, {@code PRIVATE} or {@code PUBLIC}
 * @param sameMachine    whether the address belongs to this server
 * @param connected      false once the simulator disconnects
 * @param resolvedAt     when the lookup ran
 */
public record SimulatorEndpoint(
        String ambulanceId,
        String ipAddress,
        String hostName,
        int port,
        String ipVersion,
        String scope,
        boolean sameMachine,
        boolean connected,
        Instant resolvedAt) {

    SimulatorEndpoint disconnected() {
        return new SimulatorEndpoint(ambulanceId, ipAddress, hostName, port, ipVersion, scope,
                sameMachine, false, resolvedAt);
    }
}
