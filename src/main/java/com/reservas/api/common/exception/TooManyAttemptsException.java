package com.reservas.api.common.exception;

import org.springframework.http.HttpStatus;

public class TooManyAttemptsException extends BusinessException {

    public TooManyAttemptsException() {
        super(HttpStatus.TOO_MANY_REQUESTS, "Demasiados intentos fallidos. Probá de nuevo en unos minutos.");
    }
}
