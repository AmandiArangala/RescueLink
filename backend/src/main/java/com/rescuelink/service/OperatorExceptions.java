package com.rescuelink.service;

import org.springframework.http.HttpStatus;

public final class OperatorExceptions {
    private OperatorExceptions() {}

    public static class ApiException extends RuntimeException {
        private final HttpStatus status;
        private final String code;

        public ApiException(HttpStatus status, String code, String message) {
            super(message);
            this.status = status;
            this.code = code;
        }
        public HttpStatus getStatus() { return status; }
        public String getCode() { return code; }
    }
}
