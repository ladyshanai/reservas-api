package com.reservas.api.common.exception;

import org.springframework.http.HttpStatus;

/** Failed login. Always the same message so it never reveals which field was wrong. */
public class InvalidCredentialsException extends BusinessException {

    public InvalidCredentialsException() {
        super(HttpStatus.UNAUTHORIZED, "Teléfono o contraseña incorrectos.");
    }
}
