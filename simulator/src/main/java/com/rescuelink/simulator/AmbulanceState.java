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

        // Idempotent: if the unit is already in the state this action targets,
        // treat it as a successful no-op. The dispatcher's fleet controls change
        // the backend directly (out of service / return to service) without
        // going through this simulator, so our local view can drift; without
        // this, the operator's matching action would be rejected as INVALID_STATE.
        String target = targetStatusFor(action);
        if (status.equals(target)) {
            processedActionIds.add(actionId);
            return status;
        }

        switch (action) {
            case "MISSION_COMPLETED":
                if (!"ON_EMERGENCY".equals(status)) {
                    throw new InvalidTransitionException("MISSION_COMPLETED requires ON_EMERGENCY");
                }
                status = "RETURNING";
                break;
            case "AT_HOSPITAL":
                if (!"RETURNING".equals(status) && !"OUT_OF_SERVICE".equals(status)) {
                    throw new InvalidTransitionException("AT_HOSPITAL requires RETURNING or OUT_OF_SERVICE");
                }
                status = "AT_HOSPITAL";
                break;
            case "OUT_OF_SERVICE":
                if (!"AT_HOSPITAL".equals(status)) {
                    throw new InvalidTransitionException("OUT_OF_SERVICE requires AT_HOSPITAL");
                }
                status = "OUT_OF_SERVICE";
                break;
            default:
                throw new InvalidTransitionException("unknown status action " + action);
        }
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
