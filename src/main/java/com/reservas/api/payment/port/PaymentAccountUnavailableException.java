package com.reservas.api.payment.port;

/**
 * The account of the company at the provider is not connected. Unlike a provider that does not answer, trying again
 * does not help: the company has to connect it.
 */
public class PaymentAccountUnavailableException extends PaymentProviderException {

    public PaymentAccountUnavailableException() {
        super("La cuenta de Mercado Pago de la empresa no está conectada.");
    }
}
