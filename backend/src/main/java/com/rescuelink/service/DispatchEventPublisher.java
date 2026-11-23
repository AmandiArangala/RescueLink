package com.rescuelink.service;

import com.rescuelink.entity.Assignment;

/**
 * Member 2 - integration seam for live updates.
 *
 * <p>Secure dispatch raises two of the SSE events defined in api-contract
 * section 6: {@code assignment.updated} when an assignment changes state, and
 * {@code alert} when TLS delivery to the simulator fails. The real event stream
 * belongs to Member 5. This interface keeps the assignment logic decoupled from
 * the SSE implementation: the default {@link LoggingDispatchEventPublisher} just
 * logs, and Member 5 can provide a {@code @Primary} bean that forwards to the
 * shared SSE hub without changing any Member 2 code.</p>
 */
public interface DispatchEventPublisher {

    /** Emit {@code assignment.updated} for dispatcher and operator dashboards. */
    void publishAssignmentUpdated(Assignment assignment);

    /** Emit an {@code alert} (e.g. TLS delivery failure, timeout, decline). */
    void publishAlert(String code, String message);
}
