package com.reservas.api.payment.port;

import java.math.BigDecimal;
import java.time.Instant;

import org.springframework.lang.Nullable;

/**
 * Port to the payment provider (Mercado Pago, or a simulated one for development).
 * The flow is the same for every provider: start a checkout, send the customer to its page,
 * and ask the provider how the payment went when the customer comes back or the provider gives notice.
 * The answer of the provider is the only proof of payment: nothing the browser sends is trusted.
 * Every method talks to the provider over the network, so never call them inside a database transaction.
 * They throw {@link PaymentProviderException} when the provider does not answer.
 */
public interface PaymentGateway {

    /** Name stored with each payment (e.g. SIMULATED, MERCADO_PAGO). */
    String provider();

    Checkout createCheckout(CheckoutRequest request);

    /** Asks the provider how the payment of a checkout is going. */
    PaymentOutcome outcomeOf(Charge charge);

    /**
     * Closes a checkout so nobody can pay it any more, and tells how it ended: {@link PaymentOutcome#CLOSED},
     * or something else if the customer got there first.
     */
    PaymentOutcome close(Charge charge);

    /** Gives the whole amount of an approved payment back to the customer. Asking twice never refunds twice. */
    RefundOutcome refund(Charge charge);

    /**
     * What the provider needs to charge a booking.
     *
     * @param payerEmail where the provider sends the receipt; null if the customer left none
     * @param webAddress the website of the company, where the provider sends the customer back
     * @param returnPath the page of that website
     * @param expiresAt  the checkout cannot be paid after this moment
     */
    record CheckoutRequest(String bookingCode, String description, BigDecimal amount, String currency,
                           @Nullable String payerEmail, String webAddress, String returnPath,
                           Instant expiresAt) {
    }

    /**
     * A started checkout.
     *
     * @param checkoutUrl page where the customer pays (relative for the simulated provider)
     * @param accountId   the account that collects it; null if the provider has none
     */
    record Checkout(String externalId, String checkoutUrl, @Nullable String accountId) {
    }

    /** A checkout already started, with what it must charge: the provider's answer has to match it. */
    record Charge(String externalId, String bookingCode, BigDecimal amount, String currency,
                  @Nullable String accountId) {
    }

    enum RefundOutcome {
        DONE,
        /** Accepted: the provider gives notice when it is done. */
        IN_PROCESS,
        /** Not accepted (e.g. no balance in the account, or too late): the customer still has no money back. */
        REFUSED
    }

    enum PaymentOutcome {
        /** Nobody paid yet, the checkout is still open. */
        OPEN,
        /** Paid, and the provider is still reviewing it. */
        IN_PROCESS,
        APPROVED,
        /** Not paid and it can no longer be: rejected, expired or cancelled. */
        CLOSED,
        /** The whole amount went back to the customer. */
        REFUNDED,
        DISPUTED
    }
}
