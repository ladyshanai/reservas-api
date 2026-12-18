package com.reservas.api.common.exception;

import org.springframework.http.HttpStatus;

/** A usage limit was reached (e.g. bookings per day). The message says which one. */
public class RequestLimitExceededException extends BusinessException {

    public RequestLimitExceededException(String message) {
        super(HttpStatus.TOO_MANY_REQUESTS, message);
    }
}
