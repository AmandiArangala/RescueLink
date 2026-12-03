package com.rescuelink.tcpserver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.channels.SocketChannel;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Unit tests for AmbulanceConnectionRegistry thread-safe connection tracking.
 */
@ExtendWith(MockitoExtension.class)
class AmbulanceConnectionRegistryTests {

    private AmbulanceConnectionRegistry registry;

    @Mock
    private SocketChannel channel1;

    @Mock
    private SocketChannel channel2;

    @BeforeEach
    void setUp() {
        registry = new AmbulanceConnectionRegistry();
    }

    @Test
    void registerAndLookup_shouldMapBidirectionally() {
        when(channel1.isOpen()).thenReturn(true);

        registry.register("AMB-01", channel1);

        assertTrue(registry.isConnected("AMB-01"));
        assertEquals(Optional.of(channel1), registry.getChannel("AMB-01"));
        assertEquals(Optional.of("AMB-01"), registry.getAmbulanceId(channel1));
        assertEquals(1, registry.getActiveConnectionCount());
        assertEquals(Set.of("AMB-01"), registry.getConnectedAmbulanceIds());
    }

    @Test
    void unregisterByAmbulanceId_shouldRemoveMapping() {
        when(channel1.isOpen()).thenReturn(true);
        registry.register("AMB-01", channel1);

        Optional<SocketChannel> removed = registry.unregister("AMB-01");

        assertTrue(removed.isPresent());
        assertEquals(channel1, removed.get());
        assertFalse(registry.isConnected("AMB-01"));
        assertEquals(Optional.empty(), registry.getAmbulanceId(channel1));
        assertEquals(0, registry.getActiveConnectionCount());
    }

    @Test
    void unregisterByChannel_shouldRemoveMapping() {
        when(channel1.isOpen()).thenReturn(true);
        registry.register("AMB-02", channel1);

        Optional<String> removedId = registry.unregister(channel1);

        assertTrue(removedId.isPresent());
        assertEquals("AMB-02", removedId.get());
        assertFalse(registry.isConnected("AMB-02"));
        assertEquals(0, registry.getActiveConnectionCount());
    }

    @Test
    void duplicateRegistration_shouldCloseOldChannelAndReplace() throws IOException {
        when(channel1.isOpen()).thenReturn(true);
        when(channel2.isOpen()).thenReturn(true);

        registry.register("AMB-01", channel1);
        registry.register("AMB-01", channel2);

        verify(channel1).close();
        assertEquals(Optional.of(channel2), registry.getChannel("AMB-01"));
        assertEquals(Optional.of("AMB-01"), registry.getAmbulanceId(channel2));
        assertEquals(1, registry.getActiveConnectionCount());
    }

    @Test
    void getChannel_staleClosedChannel_shouldCleanUpAndReturnEmpty() {
        when(channel1.isOpen()).thenReturn(true).thenReturn(false);

        registry.register("AMB-01", channel1);

        // When queried after channel closed
        Optional<SocketChannel> result = registry.getChannel("AMB-01");

        assertFalse(result.isPresent());
        assertFalse(registry.isConnected("AMB-01"));
    }

    @Test
    void register_invalidArguments_shouldThrowIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> registry.register(null, channel1));
        assertThrows(IllegalArgumentException.class, () -> registry.register("   ", channel1));
        assertThrows(IllegalArgumentException.class, () -> registry.register("AMB-01", null));

        when(channel1.isOpen()).thenReturn(false);
        assertThrows(IllegalArgumentException.class, () -> registry.register("AMB-01", channel1));
    }

    @Test
    void closeAll_shouldCloseAllRegisteredChannels() throws IOException {
        when(channel1.isOpen()).thenReturn(true);
        when(channel2.isOpen()).thenReturn(true);

        registry.register("AMB-01", channel1);
        registry.register("AMB-02", channel2);

        registry.closeAll();

        verify(channel1).close();
        verify(channel2).close();
        assertEquals(0, registry.getActiveConnectionCount());
        assertFalse(registry.isConnected("AMB-01"));
        assertFalse(registry.isConnected("AMB-02"));
    }
}
