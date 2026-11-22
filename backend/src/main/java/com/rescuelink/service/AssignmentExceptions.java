package com.rescuelink.service;

/**
 * Member 2 - exceptions for the assignments API, each carrying the machine
 * error code from api-contract section 11. Handled locally by
 * {@code AssignmentController}'s {@code @ExceptionHandler} methods so no shared
 * global handler needs editing.
 */
public final class AssignmentExceptions {

    private AssignmentExceptions() {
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

    /**
     * 409 conflict with a specific code, e.g. {@code REPORT_NOT_PENDING} or
     * {@code AMBULANCE_NOT_AVAILABLE}.
     */
    public static class ConflictException extends RuntimeException {
        private final String code;

        public ConflictException(String code, String message) {
            super(message);
            this.code = code;
        }

        public String getCode() {
            return code;
        }
    }
}
