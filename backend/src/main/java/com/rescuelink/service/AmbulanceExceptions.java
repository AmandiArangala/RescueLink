package com.rescuelink.service;

/**
 * Member 4 - domain exceptions for the ambulance fleet API, mapped to
 * api-contract section 11 error codes by {@code AmbulanceController}.
 */
public final class AmbulanceExceptions {

    private AmbulanceExceptions() {
    }

    /** 400 VALIDATION_FAILED. */
    public static class ValidationException extends RuntimeException {
        public ValidationException(String message) {
            super(message);
        }
    }

    /** 403 FORBIDDEN_ROLE. */
    public static class ForbiddenRoleException extends RuntimeException {
        public ForbiddenRoleException(String message) {
            super(message);
        }
    }

    /** 409 INVALID_STATE. */
    public static class InvalidStateException extends RuntimeException {
        public InvalidStateException(String message) {
            super(message);
        }
    }
}

