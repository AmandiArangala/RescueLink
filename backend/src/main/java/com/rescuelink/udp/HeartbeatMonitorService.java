package com.rescuelink.udp;

import com.rescuelink.entity.Ambulance;
import com.rescuelink.repository.AmbulanceRepository;
import com.rescuelink.service.AmbulanceEventPublisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Member 4 - tracks ambulance reachability from UDP heartbeats.
 *
 * <p>Only this monitor updates {@code Ambulance.reachable}. Changes are persisted
 * and published via {@link AmbulanceEventPublisher} only when {@code reachable}
 * transitions between {@code true} and {@code false}.</p>
 */
@Service
public class HeartbeatMonitorService implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(HeartbeatMonitorService.class);

    private final AmbulanceRepository ambulanceRepository;
    private final AmbulanceEventPublisher eventPublisher;
    private final UdpProperties udpProperties;
    private final Clock clock;
    /**
     * Wraps the scheduled check in a transaction. The scheduler calls
     * {@link #checkUnreachableAmbulances()} on {@code this}, which bypasses the
     * {@code @Transactional} proxy, and the {@code @Modifying} unreachable update
     * fails without one. Null in unit tests that call the check directly.
     */
    private final TransactionTemplate transactions;

    private ScheduledExecutorService scheduler;
    private volatile boolean running;

    @Autowired
    public HeartbeatMonitorService(
            AmbulanceRepository ambulanceRepository,
            AmbulanceEventPublisher eventPublisher,
            UdpProperties udpProperties,
            PlatformTransactionManager transactionManager
    ) {
        this(ambulanceRepository, eventPublisher, udpProperties, Clock.systemUTC(),
                new TransactionTemplate(transactionManager));
    }

    public HeartbeatMonitorService(
            AmbulanceRepository ambulanceRepository,
            AmbulanceEventPublisher eventPublisher,
            UdpProperties udpProperties,
            Clock clock
    ) {
        this(ambulanceRepository, eventPublisher, udpProperties, clock, null);
    }

    HeartbeatMonitorService(
            AmbulanceRepository ambulanceRepository,
            AmbulanceEventPublisher eventPublisher,
            UdpProperties udpProperties,
            Clock clock,
            TransactionTemplate transactions
    ) {
        this.ambulanceRepository = ambulanceRepository;
        this.eventPublisher = eventPublisher;
        this.udpProperties = udpProperties;
        this.clock = clock;
        this.transactions = transactions;
    }

    /**
     * Records a valid heartbeat for a known ambulance.
     * Unknown ambulance IDs are safely ignored.
     */
    @Transactional
    public void handleHeartbeat(HeartbeatMessage message) {
        Optional<Ambulance> found = ambulanceRepository.findById(message.ambulanceId());
        if (found.isEmpty()) {
            log.debug("Ignoring heartbeat for unknown ambulanceId={}", message.ambulanceId());
            return;
        }

        Ambulance ambulance = found.get();
        boolean wasReachable = ambulance.isReachable();
        Instant now = clock.instant();

        // Targeted update: only reachability + heartbeat time, never status. The
        // query detaches the loaded entity, so the mutations below are used for
        // the event payload only and are not flushed back over the real status.
        ambulanceRepository.markReachable(message.ambulanceId(), now);
        ambulance.setLastHeartbeatAt(now);

        if (!wasReachable) {
            ambulance.setReachable(true);
            log.info("Ambulance {} is now REACHABLE (seq={})", ambulance.getId(), message.sequence());
            publishAfterCommit(() -> eventPublisher.publishAmbulanceUpdated(ambulance));
        }
    }

    /**
     * Marks any reachable ambulance whose last heartbeat is older than
     * {@code unreachableAfterMs} (default 15s) as unreachable.
     */
    @Transactional
    public void checkUnreachableAmbulances() {
        Instant cutoff = clock.instant().minusMillis(udpProperties.getUnreachableAfterMs());

        for (Ambulance ambulance : ambulanceRepository.findAll()) {
            if (!ambulance.isReachable()) {
                continue;
            }
            Instant lastHeartbeat = ambulance.getLastHeartbeatAt();
            if (lastHeartbeat == null || lastHeartbeat.isBefore(cutoff)) {
                // Targeted update (status untouched); the detached entity is only
                // used to build the event payload below.
                ambulanceRepository.markUnreachable(ambulance.getId());
                ambulance.setReachable(false);
                long thresholdSeconds = udpProperties.getUnreachableAfterMs() / 1000L;
                log.warn("Ambulance {} marked UNREACHABLE (no heartbeat for >{}s)",
                        ambulance.getId(), thresholdSeconds);
                publishAfterCommit(() -> {
                    eventPublisher.publishAmbulanceUpdated(ambulance);
                    eventPublisher.publishAlert(
                            "AMBULANCE_UNREACHABLE",
                            "Ambulance " + ambulance.getId() + " has not sent a heartbeat for more than "
                                    + thresholdSeconds + " seconds");
                });
            }
        }
    }

    private void publishAfterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    @Override
    public void start() {
        if (!udpProperties.isEnabled() || running) {
            return;
        }
        scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread thread = new Thread(r, "udp-heartbeat-monitor");
            thread.setDaemon(true);
            return thread;
        });
        long checkInterval = Math.max(200L, udpProperties.getMonitorCheckIntervalMs());
        scheduler.scheduleAtFixedRate(
                this::runMonitorSafely,
                checkInterval,
                checkInterval,
                TimeUnit.MILLISECONDS);
        running = true;
        log.info("UDP heartbeat monitor started (unreachableAfter={}ms, checkInterval={}ms)",
                udpProperties.getUnreachableAfterMs(), checkInterval);
    }

    void runMonitorSafely() {
        try {
            if (transactions != null) {
                transactions.executeWithoutResult(status -> checkUnreachableAmbulances());
            } else {
                checkUnreachableAmbulances();
            }
        } catch (Exception ex) {
            log.error("Error during UDP heartbeat reachability check", ex);
        }
    }

    @Override
    public void stop() {
        running = false;
        if (scheduler != null) {
            scheduler.shutdownNow();
            scheduler = null;
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }
}

