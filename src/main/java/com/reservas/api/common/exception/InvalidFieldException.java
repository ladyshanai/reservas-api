package com.reservas.api.common.exception;

import java.util.Map;

import org.springframework.http.HttpStatus;

/** A form field that only the server can check. Same "errors" property as the validation errors. */
public class InvalidFieldException extends BusinessException {

    public InvalidFieldException(String field, String message) {
        super(HttpStatus.UNPROCESSABLE_CONTENT, message, Map.of("errors", Map.of(field, message)));
    }
}
