package com.rescuelink.service;

import com.rescuelink.dto.AmbulanceDtos;
import com.rescuelink.dto.AssignmentDtos;
import com.rescuelink.entity.Ambulance;
import com.rescuelink.entity.Assignment;
import com.rescuelink.event.ReportCreatedEvent;
import com.rescuelink.event.ReportUpdatedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Instant;

/**
 * Member 5 - turns domain events from the other modules into SSE events
 * (api-contract section 6).
 *
 * <ul>
 *   <li>{@code report.created} / {@code report.updated} (Member 1) - dispatchers;</li>
 *   <li>{@code assignment.updated} (Member 2) - dispatchers and that ambulance's operator;</li>
 *   <li>{@code ambulance.updated} (Member 4) - dispatchers and that ambulance's operator;</li>
 *   <li>{@code alert} (Members 2 and 4) - dispatchers.</li>
 * </ul>
 *
 * <p>Marked {@code @Primary}, so it replaces the logging placeholders
 * ({@link LoggingDispatchEventPublisher}, {@link LoggingAmbulanceEventPublisher})
 * without changing Member 2 or Member 4 code. A failure here is logged and
 * never breaks the business operation that raised the event.</p>
 */
@Primary
@Component
public class LiveEventPublisher implements DispatchEventPublisher, AmbulanceEventPublisher {

    public static final String REPORT_CREATED = "report.created";
    public static final String REPORT_UPDATED = "report.updated";
    public static final String ASSIGNMENT_UPDATED = "assignment.updated";
    public static final String AMBULANCE_UPDATED = "ambulance.updated";
    public static final String ALERT = "alert";

    private static final Logger log = LoggerFactory.getLogger(LiveEventPublisher.class);

    private final SseEventHub hub;

    public LiveEventPublisher(SseEventHub hub) {
        this.hub = hub;
    }

    /** Payload of every {@code alert} event. */
    public record Alert(String code, String message, Instant timestamp) {
    }

    @Override
    public void publishAssignmentUpdated(Assignment assignment) {
        try {
            AssignmentDtos.AssignmentResponse payload = AssignmentDtos.AssignmentResponse.from(assignment);
            hub.toDispatchersAndOperator(payload.ambulanceId(), ASSIGNMENT_UPDATED, payload);
        } catch (RuntimeException exception) {
            log.warn("Could not publish {} for assignment {}: {}",
                    ASSIGNMENT_UPDATED, assignment.getId(), exception.getMessage());
        }
    }

    @Override
    public void publishAmbulanceUpdated(Ambulance ambulance) {
        try {
            hub.toDispatchersAndOperator(ambulance.getId(), AMBULANCE_UPDATED,
                    AmbulanceDtos.AmbulanceResponse.from(ambulance));
        } catch (RuntimeException exception) {
            log.warn("Could not publish {} for ambulance {}: {}",
                    AMBULANCE_UPDATED, ambulance.getId(), exception.getMessage());
        }
    }

    /** Alerts from secure dispatch (decline, timeout, delivery failure) and monitoring (unreachable). */
    @Override
    public void publishAlert(String code, String message) {
        log.info("[alert] {}: {}", code, message);
        hub.toDispatchers(ALERT, new Alert(code, message, Instant.now()));
    }

    /** After the report is committed (or immediately if raised outside a transaction). */
    @TransactionalEventListener(fallbackExecution = true)
    public void onReportCreated(ReportCreatedEvent event) {
        hub.toDispatchers(REPORT_CREATED, event.report());
    }

    @TransactionalEventListener(fallbackExecution = true)
    public void onReportUpdated(ReportUpdatedEvent event) {
        hub.toDispatchers(REPORT_UPDATED, event.report());
    }
}
