package com.rescuelink.udp;

import java.util.Optional;

/**
 * Member 4 - UDP heartbeat wire format parser and formatter.
 * Expected format: {@code HB|<ambulanceId>|<sequence>|<epochMs>},
 * e.g. {@code HB|AMB-02|42|1794846600000}.
 */
public record HeartbeatMessage(String ambulanceId, long sequence, long timestampEpochMs) {

    private static final String PREFIX = "HB";

    /**
     * Parses a raw UDP payload into a {@link HeartbeatMessage}.
     * Returns {@link Optional#empty()} for null, blank, or malformed payloads.
     */
    public static Optional<HeartbeatMessage> parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String[] parts = raw.trim().split("\\|", -1);
        if (parts.length != 4 || !PREFIX.equals(parts[0])) {
            return Optional.empty();
        }
        String ambulanceId = parts[1].trim();
        if (ambulanceId.isEmpty()) {
            return Optional.empty();
        }
        try {
            long sequence = Long.parseLong(parts[2].trim());
            long timestampEpochMs = Long.parseLong(parts[3].trim());
            if (sequence < 0 || timestampEpochMs <= 0) {
                return Optional.empty();
            }
            return Optional.of(new HeartbeatMessage(ambulanceId, sequence, timestampEpochMs));
        } catch (NumberFormatException ex) {
            return Optional.empty();
        }
    }

    /** Formats this heartbeat into the wire protocol string. */
    public String format() {
        return PREFIX + "|" + ambulanceId + "|" + sequence + "|" + timestampEpochMs;
    }
}

