package com.reservas.api.common.exception;

import org.springframework.http.HttpStatus;

/** A business rule was violated (e.g. no seats left). */
public class BusinessRuleException extends BusinessException {

    public BusinessRuleException(String message) {
        super(HttpStatus.UNPROCESSABLE_CONTENT, message);
    }
}
