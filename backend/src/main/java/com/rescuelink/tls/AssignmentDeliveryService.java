package com.rescuelink.tls;

import com.rescuelink.entity.Assignment;
import com.rescuelink.entity.EmergencyReport;
import com.rescuelink.service.DispatchEventPublisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Member 2 - builds the encrypted assignment payload and hands it to the
 * {@link TlsAssignmentServer} for delivery over TLS (port 9443). On failure it
 * raises a {@code DELIVERY_FAILED} alert through the {@link DispatchEventPublisher}.
 *
 * <p>Called after the reservation transaction commits (see
 * {@code AssignmentServiceImpl}), matching api-contract section 3: "TLS delivery
 * runs after the transaction commits."</p>
 *
 * <p>The payload is built by hand rather than with Jackson so this networking
 * code carries no JSON-library dependency and is unaffected by the Jackson 2/3
 * package change in Spring Boot 4.</p>
 */
@Service
public class AssignmentDeliveryService {

    private static final Logger log = LoggerFactory.getLogger(AssignmentDeliveryService.class);

    private final TlsAssignmentServer tlsServer;
    private final DispatchEventPublisher events;

    public AssignmentDeliveryService(TlsAssignmentServer tlsServer, DispatchEventPublisher events) {
        this.tlsServer = tlsServer;
        this.events = events;
    }

    public void deliver(Assignment assignment) {
        if (!attemptDelivery(assignment)) {
            events.publishAlert("DELIVERY_FAILED",
                    "Assignment " + assignment.getId()
                            + " could not be delivered to the simulator over TLS");
        }
    }

    /**
     * One delivery attempt with no alert, so a caller (Member 5's delivery
     * jobs) can retry and decide when to report a failure.
     */
    public boolean attemptDelivery(Assignment assignment) {
        boolean delivered = tlsServer.deliver(assignment.getAmbulance().getId(), buildPayload(assignment));
        if (delivered) {
            log.info("Assignment {} delivered to simulator over TLS", assignment.getId());
        }
        return delivered;
    }

    private String buildPayload(Assignment assignment) {
        EmergencyReport report = assignment.getReport();
        String emergencyType = report.getEmergencyType() != null
                ? report.getEmergencyType().name() : null;
        String deadline = assignment.getResponseDeadline() != null
                ? assignment.getResponseDeadline().toString() : null;

        StringBuilder json = new StringBuilder(160);
        json.append('{');
        appendString(json, "type", "ASSIGNMENT").append(',');
        appendNumber(json, "assignmentId", assignment.getId()).append(',');
        appendNumber(json, "reportId", report.getId()).append(',');
        appendString(json, "ambulanceId", assignment.getAmbulance().getId()).append(',');
        appendString(json, "emergencyType", emergencyType).append(',');
        appendString(json, "locationText", report.getLocationText()).append(',');
        appendString(json, "description", report.getDescription()).append(',');
        appendString(json, "responseDeadline", deadline);
        json.append('}');
        return json.toString();
    }

    private static StringBuilder appendNumber(StringBuilder json, String key, Number value) {
        return json.append('"').append(key).append("\":").append(value);
    }

    private static StringBuilder appendString(StringBuilder json, String key, String value) {
        json.append('"').append(key).append("\":");
        if (value == null) {
            json.append("null");
        } else {
            json.append('"').append(escape(value)).append('"');
        }
        return json;
    }

    private static String escape(String value) {
        StringBuilder out = new StringBuilder(value.length() + 8);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.toString();
    }
}
