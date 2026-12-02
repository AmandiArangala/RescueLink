package com.rescuelink.udp;

import com.rescuelink.entity.Ambulance;
import com.rescuelink.repository.AmbulanceRepository;
import com.rescuelink.service.AmbulanceEventPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HeartbeatMonitorServiceTests {

    @Mock
    private AmbulanceRepository ambulanceRepository;

    @Mock
    private AmbulanceEventPublisher eventPublisher;

    private AtomicReference<Instant> nowRef;
    private HeartbeatMonitorService monitorService;

    @BeforeEach
    void setUp() {
        nowRef = new AtomicReference<>(Instant.parse("2026-11-26T10:00:00Z"));
        Clock mutableClock = new Clock() {
            @Override
            public java.time.ZoneId getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(java.time.ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return nowRef.get();
            }
        };

        UdpProperties props = new UdpProperties();
        props.setUnreachableAfterMs(15_000L);
        monitorService = new HeartbeatMonitorService(ambulanceRepository, eventPublisher, props, mutableClock);
    }

    @Test
    void unknownAmbulanceHeartbeatIsIgnored() {
        when(ambulanceRepository.findById("AMB-99")).thenReturn(Optional.empty());

        monitorService.handleHeartbeat(new HeartbeatMessage("AMB-99", 1L, 1794846600000L));

        verify(ambulanceRepository, never()).save(any());
        verify(eventPublisher, never()).publishAmbulanceUpdated(any());
    }

    @Test
    void firstHeartbeatMarksReachableAndPublishesOnce() {
        Ambulance amb = new Ambulance("AMB-01", "Ambulance unit 1");
        amb.setReachable(false);
        when(ambulanceRepository.findById("AMB-01")).thenReturn(Optional.of(amb));

        // First heartbeat -> transitions false -> true and publishes
        monitorService.handleHeartbeat(new HeartbeatMessage("AMB-01", 1L, 1794846600000L));
        assertTrue(amb.isReachable());
        assertEquals(nowRef.get(), amb.getLastHeartbeatAt());

        // Second heartbeat while already reachable -> updates timestamp, does NOT re-publish
        nowRef.set(nowRef.get().plusSeconds(5));
        monitorService.handleHeartbeat(new HeartbeatMessage("AMB-01", 2L, 1794846605000L));
        assertEquals(nowRef.get(), amb.getLastHeartbeatAt());

        verify(eventPublisher, times(1)).publishAmbulanceUpdated(amb);
        verify(eventPublisher, never()).publishAlert(anyString(), anyString());
    }

    @Test
    void marksUnreachableOnlyAfterMoreThan15SecondsAndPublishesOnce() {
        Ambulance amb = new Ambulance("AMB-02", "Ambulance unit 2");
        amb.setReachable(true);
        amb.setLastHeartbeatAt(nowRef.get());
        when(ambulanceRepository.findAll()).thenReturn(List.of(amb));

        // At exactly 15s -> still reachable ("more than 15 seconds")
        nowRef.set(nowRef.get().plusSeconds(15));
        monitorService.checkUnreachableAmbulances();
        assertTrue(amb.isReachable());
        verify(eventPublisher, never()).publishAmbulanceUpdated(any());

        // At 16s -> becomes unreachable, publishes ambulance.updated + alert
        nowRef.set(nowRef.get().plusSeconds(1));
        monitorService.checkUnreachableAmbulances();
        assertFalse(amb.isReachable());
        verify(eventPublisher, times(1)).publishAmbulanceUpdated(amb);
        verify(eventPublisher, times(1)).publishAlert(eq("AMBULANCE_UNREACHABLE"), anyString());

        // Subsequent check while already unreachable -> no duplicate events
        nowRef.set(nowRef.get().plusSeconds(5));
        monitorService.checkUnreachableAmbulances();
        verify(eventPublisher, times(1)).publishAmbulanceUpdated(amb);
    }

    @Test
    void scheduledCheckRunsInsideATransaction() {
        // The scheduler calls the check on `this`, bypassing @Transactional; the
        // @Modifying markUnreachable query needs a real transaction around it.
        Ambulance amb = new Ambulance("AMB-03", "Ambulance unit 3");
        amb.setReachable(true);
        amb.setLastHeartbeatAt(nowRef.get());
        AtomicBoolean inTransaction = new AtomicBoolean();
        when(ambulanceRepository.findAll()).thenReturn(List.of(amb));
        when(ambulanceRepository.markUnreachable("AMB-03")).thenAnswer(call -> {
            inTransaction.set(TransactionSynchronizationManager.isActualTransactionActive());
            return 1;
        });

        UdpProperties props = new UdpProperties();
        props.setUnreachableAfterMs(15_000L);
        PlatformTransactionManager txManager = new AbstractPlatformTransactionManager() {
            @Override
            protected Object doGetTransaction() {
                return new Object();
            }

            @Override
            protected void doBegin(Object transaction, TransactionDefinition definition) {
            }

            @Override
            protected void doCommit(DefaultTransactionStatus status) {
            }

            @Override
            protected void doRollback(DefaultTransactionStatus status) {
            }
        };
        HeartbeatMonitorService scheduled = new HeartbeatMonitorService(
                ambulanceRepository, eventPublisher, props, Clock.fixed(nowRef.get().plusSeconds(16), ZoneOffset.UTC),
                new TransactionTemplate(txManager));

        scheduled.runMonitorSafely();

        assertTrue(inTransaction.get(), "markUnreachable must run inside a transaction");
        assertFalse(amb.isReachable());
        // Events go out after commit.
        verify(eventPublisher, times(1)).publishAmbulanceUpdated(amb);
        verify(eventPublisher, times(1)).publishAlert(eq("AMBULANCE_UNREACHABLE"), anyString());
    }
}

