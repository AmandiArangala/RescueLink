package com.rescuelink.udp;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HeartbeatMessageTests {

    @Test
    void parsesValidHeartbeatMessage() {
        Optional<HeartbeatMessage> parsed = HeartbeatMessage.parse("HB|AMB-02|42|1794846600000\n");

        assertTrue(parsed.isPresent());
        assertEquals("AMB-02", parsed.get().ambulanceId());
        assertEquals(42L, parsed.get().sequence());
        assertEquals(1794846600000L, parsed.get().timestampEpochMs());
        assertEquals("HB|AMB-02|42|1794846600000", parsed.get().format());
    }

    @Test
    void rejectsMalformedHeartbeatMessages() {
        assertTrue(HeartbeatMessage.parse(null).isEmpty());
        assertTrue(HeartbeatMessage.parse("").isEmpty());
        assertTrue(HeartbeatMessage.parse("PING|AMB-01|1|1794846600000").isEmpty());
        assertTrue(HeartbeatMessage.parse("HB|AMB-01|1").isEmpty());
        assertTrue(HeartbeatMessage.parse("HB||1|1794846600000").isEmpty());
        assertTrue(HeartbeatMessage.parse("HB|AMB-01|abc|1794846600000").isEmpty());
        assertTrue(HeartbeatMessage.parse("HB|AMB-01|-1|1794846600000").isEmpty());
        assertTrue(HeartbeatMessage.parse("HB|AMB-01|1|0").isEmpty());
    }
}

