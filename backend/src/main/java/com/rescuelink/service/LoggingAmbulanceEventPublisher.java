package com.rescuelink.service;

import com.rescuelink.entity.Ambulance;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Default {@link AmbulanceEventPublisher} that logs events until Member 5's
 * SSE-backed {@code @Primary} implementation is wired in.
 */
@Component
public class LoggingAmbulanceEventPublisher implements AmbulanceEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(LoggingAmbulanceEventPublisher.class);

    @Override
    public void publishAmbulanceUpdated(Ambulance ambulance) {
        log.info("[event] ambulance.updated id={} status={} reachable={} lastHeartbeatAt={}",
                ambulance.getId(),
                ambulance.getStatus(),
                ambulance.isReachable(),
                ambulance.getLastHeartbeatAt());
    }

    @Override
    public void publishAlert(String code, String message) {
        log.warn("[event] alert code={} message={}", code, message);
    }
}

