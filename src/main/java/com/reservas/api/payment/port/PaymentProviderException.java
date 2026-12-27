package com.reservas.api.payment.port;

import org.springframework.http.HttpStatus;

import com.reservas.api.common.exception.BusinessException;

/** The payment provider did not answer, or not in a way that can be trusted. Nothing is assumed about the payment. */
public class PaymentProviderException extends BusinessException {

    public PaymentProviderException(Throwable cause) {
        super(HttpStatus.SERVICE_UNAVAILABLE, "No pudimos comunicarnos con Mercado Pago. Probá de nuevo en unos minutos.");
        initCause(cause);
    }

    protected PaymentProviderException(String message) {
        super(HttpStatus.SERVICE_UNAVAILABLE, message);
    }
}
