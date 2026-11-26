package com.rescuelink.service;

import com.rescuelink.entity.Ambulance;

/**
 * Member 4 - integration seam for live fleet updates.
 *
 * <p>Ambulance monitoring raises {@code ambulance.updated} when an ambulance's
 * status or reachability changes, and {@code alert} when an ambulance becomes
 * unreachable. Member 5 can provide an SSE-backed {@code @Primary} bean without
 * modifying any Member 4 code.</p>
 */
public interface AmbulanceEventPublisher {

    /** Emit {@code ambulance.updated} for dispatcher and operator dashboards. */
    void publishAmbulanceUpdated(Ambulance ambulance);

    /** Emit an {@code alert} (e.g. {@code AMBULANCE_UNREACHABLE}). */
    void publishAlert(String code, String message);
}

