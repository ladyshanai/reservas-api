package com.reservas.api.payment.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import com.reservas.api.common.tenant.TenantContext;
import com.reservas.api.core.booking.service.BookingCancelled;

/**
 * Closes the checkout of a cancelled booking, once the cancellation is saved and in the background. If it fails
 * nothing is lost: the checkout expires by itself, and a payment made meanwhile is marked to be refunded.
 */
@Component
public class CancelledBookingCheckout {

    private static final Logger log = LoggerFactory.getLogger(CancelledBookingCheckout.class);

    private final PaymentService payments;
    private final TenantContext tenantContext;

    public CancelledBookingCheckout(PaymentService payments, TenantContext tenantContext) {
        this.payments = payments;
        this.tenantContext = tenantContext;
    }

    @Async
    @TransactionalEventListener
    public void onBookingCancelled(BookingCancelled booking) {
        try {
            tenantContext.runAs(booking.companyId(), () -> {
                payments.closeCheckout(booking.bookingId());
                return null;
            });
        } catch (RuntimeException e) {
            log.warn("No se pudo cerrar el pago de la reserva cancelada {}: {}", booking.bookingId(), e.getMessage());
        }
    }
}
