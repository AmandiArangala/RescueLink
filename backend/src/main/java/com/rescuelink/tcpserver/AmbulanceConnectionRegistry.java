package com.rescuelink.tcpserver;

import java.io.IOException;
import java.nio.channels.SocketChannel;
import java.util.Collections;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Thread-safe registry maintaining active Java NIO SocketChannel connections
 * for registered ambulance vehicle simulators (e.g. AMB-01, AMB-02).
 * Enables bidirectional lookup between ambulance IDs and open TCP channels.
 * Matches docs/api-contract.md (Section 7: Simulator networking).
 */
@Component
public class AmbulanceConnectionRegistry {

    private static final Logger log = LoggerFactory.getLogger(AmbulanceConnectionRegistry.class);

    private final ConcurrentMap<String, SocketChannel> ambulanceToChannel = new ConcurrentHashMap<>();
    private final ConcurrentMap<SocketChannel, String> channelToAmbulance = new ConcurrentHashMap<>();

    /**
     * Associates an ambulance ID with an active SocketChannel upon receiving a HELLO message.
     * If an older channel was previously registered for the same ID, it is closed and replaced.
     *
     * @param ambulanceId the identifier of the ambulance (e.g. "AMB-01")
     * @param channel the active, open SocketChannel
     */
    public void register(String ambulanceId, SocketChannel channel) {
        if (ambulanceId == null || ambulanceId.isBlank()) {
            throw new IllegalArgumentException("Ambulance ID must not be null or blank");
        }
        if (channel == null || !channel.isOpen()) {
            throw new IllegalArgumentException("SocketChannel must be non-null and open");
        }

        SocketChannel existingChannel = ambulanceToChannel.put(ambulanceId, channel);
        if (existingChannel != null && existingChannel != channel && existingChannel.isOpen()) {
            try {
                log.warn("Replacing existing connection for ambulance {}", ambulanceId);
                channelToAmbulance.remove(existingChannel);
                existingChannel.close();
            } catch (IOException e) {
                log.debug("Error closing replaced channel for {}: {}", ambulanceId, e.getMessage());
            }
        }

        channelToAmbulance.put(channel, ambulanceId);
        log.info("Registered TCP connection for ambulance [{}]", ambulanceId);
    }

    /**
     * Unregisters an ambulance by its ID and returns the removed channel, if any.
     */
    public Optional<SocketChannel> unregister(String ambulanceId) {
        if (ambulanceId == null) {
            return Optional.empty();
        }
        SocketChannel channel = ambulanceToChannel.remove(ambulanceId);
        if (channel != null) {
            channelToAmbulance.remove(channel);
            log.info("Unregistered TCP connection for ambulance [{}]", ambulanceId);
            return Optional.of(channel);
        }
        return Optional.empty();
    }

    /**
     * Unregisters a connection by its SocketChannel (e.g. on channel EOF or exception)
     * and returns the associated ambulance ID, if it had registered.
     */
    public Optional<String> unregister(SocketChannel channel) {
        if (channel == null) {
            return Optional.empty();
        }
        String ambulanceId = channelToAmbulance.remove(channel);
        if (ambulanceId != null) {
            ambulanceToChannel.remove(ambulanceId);
            log.info("Unregistered TCP connection for channel of ambulance [{}]", ambulanceId);
            return Optional.of(ambulanceId);
        }
        return Optional.empty();
    }

    /**
     * Retrieves the active SocketChannel for a given ambulance ID.
     */
    public Optional<SocketChannel> getChannel(String ambulanceId) {
        if (ambulanceId == null) {
            return Optional.empty();
        }
        SocketChannel channel = ambulanceToChannel.get(ambulanceId);
        if (channel != null && channel.isOpen()) {
            return Optional.of(channel);
        } else if (channel != null) {
            // Clean up stale closed channel
            unregister(ambulanceId);
        }
        return Optional.empty();
    }

    /**
     * Retrieves the ambulance ID associated with a given SocketChannel.
     */
    public Optional<String> getAmbulanceId(SocketChannel channel) {
        if (channel == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(channelToAmbulance.get(channel));
    }

    /**
     * Checks whether an ambulance currently has an open TCP connection.
     */
    public boolean isConnected(String ambulanceId) {
        return getChannel(ambulanceId).isPresent();
    }

    /**
     * Returns an unmodifiable set of all currently connected ambulance IDs.
     */
    public Set<String> getConnectedAmbulanceIds() {
        return Collections.unmodifiableSet(ambulanceToChannel.keySet());
    }

    /**
     * Returns the count of active registered ambulance connections.
     */
    public int getActiveConnectionCount() {
        return ambulanceToChannel.size();
    }

    /**
     * Clears and closes all registered connections (used during server shutdown).
     */
    public void closeAll() {
        log.info("Closing all active ambulance TCP connections (count: {})", ambulanceToChannel.size());
        ambulanceToChannel.forEach((id, channel) -> {
            try {
                if (channel.isOpen()) {
                    channel.close();
                }
            } catch (IOException e) {
                log.debug("Error closing channel for {}: {}", id, e.getMessage());
            }
        });
        ambulanceToChannel.clear();
        channelToAmbulance.clear();
    }
}
