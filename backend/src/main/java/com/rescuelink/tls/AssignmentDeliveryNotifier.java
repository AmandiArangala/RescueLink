package com.rescuelink.tls;

import com.rescuelink.event.AssignmentDeliveredEvent;
import com.rescuelink.service.DispatchEventPublisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Member 2 - closes the delivery loop for the dispatcher.
 *
 * <p>When the simulator acknowledges a secure assignment it sends {@code DELIVERED}
 * over the TCP control channel; Member 1's dispatcher publishes an
 * {@link AssignmentDeliveredEvent}. Previously nothing consumed it, so the
 * dispatcher never saw that the assignment had actually reached the ambulance.
 * This listener turns that event into a dispatcher-facing live notification
 * ({@code ASSIGNMENT_DELIVERED}) through the existing {@link DispatchEventPublisher}
 * SSE alert channel, so delivery progress shows up on the board in real time.</p>
 */
@Component
public class AssignmentDeliveryNotifier {

    private static final Logger log = LoggerFactory.getLogger(AssignmentDeliveryNotifier.class);

    private final DispatchEventPublisher events;

    public AssignmentDeliveryNotifier(DispatchEventPublisher events) {
        this.events = events;
    }

    @EventListener
    public void onDelivered(AssignmentDeliveredEvent event) {
        String ambulance = event.ambulanceId() != null ? event.ambulanceId() : "the ambulance";
        log.info("Assignment {} confirmed delivered by {}", event.assignmentId(), ambulance);
        events.publishAlert("ASSIGNMENT_DELIVERED",
                "Assignment " + event.assignmentId() + " delivered to " + ambulance);
    }
}
