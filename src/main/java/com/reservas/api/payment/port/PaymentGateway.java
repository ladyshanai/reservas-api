package com.reservas.api.payment.port;

import java.math.BigDecimal;

/**
 * Port to the payment provider (Mercado Pago later; a simulated one for now).
 * The flow is the same for every provider: start a checkout, send the customer to its page,
 * and when the customer comes back ask the provider how the payment went. The answer of the
 * provider is the only proof of payment: nothing the browser sends is trusted.
 */
public interface PaymentGateway {

    /** Name stored with each payment (e.g. SIMULATED, MERCADO_PAGO). */
    String provider();

    Checkout createCheckout(CheckoutRequest request);

    /** Asks the provider how the payment of a checkout is going. */
    PaymentOutcome outcomeOf(String externalId);

    /**
     * What the provider needs to charge a booking.
     *
     * @param returnPath where the provider sends the customer back, relative to the web app
     */
    record CheckoutRequest(String bookingCode, String description, BigDecimal amount, String currency,
                           String returnPath) {
    }

    /**
     * A started checkout.
     *
     * @param checkoutUrl page where the customer pays (relative for the simulated provider)
     */
    record Checkout(String externalId, String checkoutUrl) {
    }

    enum PaymentOutcome {
        APPROVED,
        PENDING,
        REJECTED
    }
}
