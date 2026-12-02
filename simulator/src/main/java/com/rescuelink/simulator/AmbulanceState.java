package com.rescuelink.simulator;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class AmbulanceState {
    private String status = "AT_HOSPITAL";
    private Long assignmentId;
    private final Set<String> processedActionIds = ConcurrentHashMap.newKeySet();

    public synchronized void assign(Long assignmentId) {
        this.assignmentId = assignmentId;
        status = "ASSIGNED";
    }

    public synchronized String applyDecision(String actionId, Long assignmentId, String decision)
            throws InvalidTransitionException {
        if (processedActionIds.contains(actionId)) {
            return status;
        }
        if (assignmentId != null && this.assignmentId != null
                && !this.assignmentId.equals(assignmentId)) {
            throw new InvalidTransitionException("assignment mismatch");
        }
        if (!"ASSIGNED".equals(status)) {
            throw new InvalidTransitionException("APPLY_DECISION requires ASSIGNED, found " + status);
        }

        if ("ACCEPT".equals(decision)) {
            status = "ON_EMERGENCY";
        } else if ("DECLINE".equals(decision)) {
            status = "AT_HOSPITAL";
        } else {
            throw new InvalidTransitionException("unknown decision " + decision);
        }
        processedActionIds.add(actionId);
        return status;
    }

    public synchronized String applyStatus(String actionId, String action)
            throws InvalidTransitionException {
        if (processedActionIds.contains(actionId)) {
            return status;
        }

        // The backend validates every operator status action against the
        // authoritative database before sending it here, so it is the source of
        // truth. This in-memory state can legitimately differ from it - most
        // commonly after the simulator restarts and resets to AT_HOSPITAL while
        // the ambulance was mid-mission. Follow the backend's commanded target
        // rather than rejecting a local mismatch (which stranded the unit as
        // INVALID_STATE and left it un-assignable).
        status = targetStatusFor(action);
        processedActionIds.add(actionId);
        return status;
    }

    /** The ambulance status each operator status action moves the unit to. */
    private static String targetStatusFor(String action) throws InvalidTransitionException {
        switch (action) {
            case "MISSION_COMPLETED":
                return "RETURNING";
            case "AT_HOSPITAL":
                return "AT_HOSPITAL";
            case "OUT_OF_SERVICE":
                return "OUT_OF_SERVICE";
            default:
                throw new InvalidTransitionException("unknown status action " + action);
        }
    }

    public synchronized String status() {
        return status;
    }

    public Long assignmentId() {
        return assignmentId;
    }

    public static final class InvalidTransitionException extends Exception {
        public InvalidTransitionException(String message) {
            super(message);
        }
    }
}
