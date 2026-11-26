package com.rescuelink.udp;

import com.rescuelink.entity.Ambulance;
import com.rescuelink.repository.AmbulanceRepository;
import com.rescuelink.service.AmbulanceEventPublisher;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.ByteBuffer;
import java.nio.channels.DatagramChannel;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UdpHeartbeatIntegrationTests {

    @Mock
    private AmbulanceRepository ambulanceRepository;

    @Mock
    private AmbulanceEventPublisher eventPublisher;

    private UdpHeartbeatReceiver receiver;

    @AfterEach
    void tearDown() {
        if (receiver != null) {
            receiver.stop();
        }
    }

    @Test
    void receiverAcceptsRealUdpDatagramAndIgnoresMalformedPackets() throws Exception {
        Ambulance amb = new Ambulance("AMB-01", "Ambulance unit 1");
        amb.setReachable(false);
        when(ambulanceRepository.findById("AMB-01")).thenReturn(Optional.of(amb));
        when(ambulanceRepository.save(any(Ambulance.class))).thenAnswer(inv -> inv.getArgument(0));

        UdpProperties props = new UdpProperties();
        props.setPort(0); // ephemeral port
        props.setEnabled(true);

        HeartbeatMonitorService monitor = new HeartbeatMonitorService(
                ambulanceRepository, eventPublisher, props, Clock.systemUTC());
        receiver = new UdpHeartbeatReceiver(props, monitor);
        receiver.start();

        int port = receiver.getBoundPort();
        assertTrue(port > 0);

        // Send a malformed packet first, then a real heartbeat via UdpHeartbeatSender
        try (DatagramChannel raw = DatagramChannel.open();
             UdpHeartbeatSender sender = new UdpHeartbeatSender("127.0.0.1", port, 5000L)) {
            raw.send(ByteBuffer.wrap("BAD|PACKET".getBytes(StandardCharsets.UTF_8)),
                    new InetSocketAddress("127.0.0.1", port));
            sender.sendHeartbeat("AMB-01");
        }

        verify(eventPublisher, timeout(2000).times(1)).publishAmbulanceUpdated(amb);
        assertTrue(amb.isReachable());
    }
}

