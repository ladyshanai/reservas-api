package com.reservas.api.common.exception;

import java.util.Map;

import org.springframework.http.HttpStatus;

/** The request conflicts with the current state (e.g. duplicated data). */
public class ConflictException extends BusinessException {

    public ConflictException(String message) {
        super(HttpStatus.CONFLICT, message);
    }

    /** Conflict that lists what is in the way, e.g. {@code Map.of("bookings", list)}. */
    public ConflictException(String message, Map<String, Object> details) {
        super(HttpStatus.CONFLICT, message, details);
    }
}
