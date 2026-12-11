package com.reservas.api.common.exception;

import org.springframework.http.HttpStatus;

/** A requested resource does not exist. */
public class NotFoundException extends BusinessException {

    public NotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, message);
    }
}
