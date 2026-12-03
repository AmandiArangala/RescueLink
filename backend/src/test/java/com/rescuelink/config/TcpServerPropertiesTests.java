package com.rescuelink.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Unit tests for TcpServerProperties defaults and mutators.
 */
class TcpServerPropertiesTests {

    @Test
    void defaultValues_shouldMatchContract() {
        TcpServerProperties properties = new TcpServerProperties();

        assertEquals(9001, properties.getPort());
        assertEquals("0.0.0.0", properties.getHost());
        assertEquals(8192, properties.getBufferSize());
        assertEquals(65536, properties.getMaxFrameSize());
        assertTrue(properties.isEnabled());
    }

    @Test
    void customSetters_shouldUpdateValues() {
        TcpServerProperties properties = new TcpServerProperties();

        properties.setPort(9090);
        properties.setHost("127.0.0.1");
        properties.setBufferSize(16384);
        properties.setMaxFrameSize(131072);
        properties.setEnabled(false);

        assertEquals(9090, properties.getPort());
        assertEquals("127.0.0.1", properties.getHost());
        assertEquals(16384, properties.getBufferSize());
        assertEquals(131072, properties.getMaxFrameSize());
        assertFalse(properties.isEnabled());
    }
}
