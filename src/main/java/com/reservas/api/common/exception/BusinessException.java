package com.reservas.api.common.exception;

import java.util.Map;

import org.springframework.http.HttpStatus;

/**
 * Base of every controlled error. Carries the HTTP status and a message
 * meant for the end user (in Spanish). The global handler turns it into a response.
 * Optional details (e.g. the bookings that block an action) are added to the response body.
 */
public class BusinessException extends RuntimeException {

    private final HttpStatus status;
    private final transient Map<String, Object> details;

    public BusinessException(HttpStatus status, String message) {
        this(status, message, Map.of());
    }

    public BusinessException(HttpStatus status, String message, Map<String, Object> details) {
        super(message);
        this.status = status;
        this.details = Map.copyOf(details);
    }

    public HttpStatus getStatus() {
        return status;
    }

    public Map<String, Object> getDetails() {
        return details;
    }
}
