package com.rescuelink.service;

import com.rescuelink.entity.Ambulance;
import com.rescuelink.entity.Ambulance.AmbulanceStatus;
import com.rescuelink.entity.Assignment;
import com.rescuelink.entity.StatusHistory;
import com.rescuelink.repository.StatusHistoryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Objects;

/**
 * Member 4 - reusable service for recording ambulance status transitions in {@code status_history}.
 * Other members (e.g. Member 2 dispatch, Member 3 operator/simulator, Member 5 timeout jobs)
 * can inject this service to log every status change consistently.
 */
@Service
public class StatusHistoryService {

    private final StatusHistoryRepository statusHistoryRepository;

    public StatusHistoryService(StatusHistoryRepository statusHistoryRepository) {
        this.statusHistoryRepository = statusHistoryRepository;
    }

    /**
     * Records a status transition with an optional associated assignment.
     *
     * @param ambulance   the ambulance whose status changed (required)
     * @param assignment  associated assignment, or {@code null} for fleet-level changes
     * @param oldStatus   previous ambulance status (required)
     * @param newStatus   new ambulance status (required)
     * @return the persisted {@link StatusHistory} entry
     */
    @Transactional
    public StatusHistory recordTransition(
            Ambulance ambulance,
            Assignment assignment,
            AmbulanceStatus oldStatus,
            AmbulanceStatus newStatus
    ) {
        Objects.requireNonNull(ambulance, "ambulance must not be null");
        Objects.requireNonNull(oldStatus, "oldStatus must not be null");
        Objects.requireNonNull(newStatus, "newStatus must not be null");

        StatusHistory entry = new StatusHistory(ambulance, assignment, oldStatus, newStatus, Instant.now());
        return statusHistoryRepository.save(entry);
    }

    /**
     * Convenience overload for transitions not tied to a specific assignment.
     */
    @Transactional
    public StatusHistory recordTransition(
            Ambulance ambulance,
            AmbulanceStatus oldStatus,
            AmbulanceStatus newStatus
    ) {
        return recordTransition(ambulance, null, oldStatus, newStatus);
    }
}

