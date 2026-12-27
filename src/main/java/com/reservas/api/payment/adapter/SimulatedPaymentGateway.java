package com.reservas.api.payment.adapter;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.reservas.api.payment.port.PaymentGateway;

/**
 * Test payment provider: every payment is approved and the customer goes straight back to the
 * result page. Only for development: {@code SimulatedProvidersCheck} stops the application if it is chosen in production.
 */
@Component
@ConditionalOnProperty(name = "app.payments.provider", havingValue = "simulated")
public class SimulatedPaymentGateway implements PaymentGateway {

    private static final Logger log = LoggerFactory.getLogger(SimulatedPaymentGateway.class);

    @Override
    public String provider() {
        return "SIMULATED";
    }

    @Override
    public Checkout createCheckout(CheckoutRequest request) {
        log.warn("Pago SIMULADO para la reserva {}: se aprueba sin cobrar.", request.bookingCode());
        return new Checkout("sim-" + UUID.randomUUID(), request.returnPath(), null);
    }

    @Override
    public PaymentOutcome outcomeOf(Charge charge) {
        return PaymentOutcome.APPROVED;
    }

    @Override
    public PaymentOutcome close(Charge charge) {
        return PaymentOutcome.CLOSED;
    }

    @Override
    public RefundOutcome refund(Charge charge) {
        return RefundOutcome.DONE;
    }
}
