package com.rescuelink.service;

import com.rescuelink.entity.Assignment;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Default {@link DispatchEventPublisher} that logs events.
 *
 * <p>Handover note for Member 5: when you add an SSE-backed publisher, annotate
 * your implementation with {@code @Primary} so it is the one injected; this
 * logging bean then becomes a harmless fallback (no change needed here).</p>
 */
@Component
public class LoggingDispatchEventPublisher implements DispatchEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(LoggingDispatchEventPublisher.class);

    @Override
    public void publishAssignmentUpdated(Assignment assignment) {
        log.info("[event] assignment.updated id={} status={} report={} ambulance={}",
                assignment.getId(),
                assignment.getStatus(),
                assignment.getReport() != null ? assignment.getReport().getId() : null,
                assignment.getAmbulance() != null ? assignment.getAmbulance().getId() : null);
    }

    @Override
    public void publishAlert(String code, String message) {
        log.warn("[event] alert code={} message={}", code, message);
    }
}
