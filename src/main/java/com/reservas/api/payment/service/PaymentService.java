package com.reservas.api.payment.service;

import java.time.Clock;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.core.booking.repository.BookingRepository;
import com.reservas.api.core.booking.service.BookingLookup;
import com.reservas.api.core.booking.service.HeldPlaceRelease;
import com.reservas.api.payment.domain.Payment;
import com.reservas.api.payment.domain.PaymentStatus;
import com.reservas.api.payment.port.PaymentGateway;
import com.reservas.api.payment.port.PaymentGateway.CheckoutRequest;
import com.reservas.api.payment.repository.PaymentRepository;

/**
 * Payment of fixed-price bookings: start the checkout, confirm the booking once the provider
 * approves the payment, and expire the bookings that were not paid in time.
 */
@Service
public class PaymentService {

    static final String CURRENCY = "ARS";
    /** Page of the web app the customer comes back to after paying. */
    static final String RETURN_PATH = "/pago/resultado?codigo=";

    static final String NOT_AWAITING = "La reserva no está esperando un pago.";
    static final String OVERDUE = "Se venció el tiempo para pagar. Hacé una nueva reserva.";

    private final BookingLookup lookup;
    private final BookingRepository bookings;
    private final PaymentRepository payments;
    private final PaymentGateway gateway;
    private final HeldPlaceRelease heldPlaces;
    private final Clock clock;

    public PaymentService(BookingLookup lookup, BookingRepository bookings, PaymentRepository payments,
                          PaymentGateway gateway, HeldPlaceRelease heldPlaces, Clock clock) {
        this.lookup = lookup;
        this.bookings = bookings;
        this.payments = payments;
        this.gateway = gateway;
        this.heldPlaces = heldPlaces;
        this.clock = clock;
    }

    /** Starts (or starts again) the payment of a booking. Code and phone prove it is yours. */
    @Transactional
    public String checkout(String code, String phone, String clientIp) {
        Booking booking = lookup.find(code, phone, clientIp);
        requireAwaitingPayment(booking);
        Payment payment = payments.findByBookingId(booking.getId())
                .orElseGet(() -> new Payment(booking, CURRENCY));
        PaymentGateway.Checkout checkout = gateway.createCheckout(new CheckoutRequest(booking.getCode(),
                booking.getOffering().getName() + " - reserva " + booking.getCode(), payment.getAmount(),
                payment.getCurrency(), RETURN_PATH + booking.getCode()));
        payment.startCheckout(gateway.provider(), checkout.externalId());
        payments.save(payment);
        return checkout.checkoutUrl();
    }

    /**
     * The customer is back from the payment page: ask the provider and confirm the booking if the payment
     * was approved. Only the code is needed: the answer says nothing about the customer, and the booking
     * is confirmed only on the provider's word. Calling it again after a success changes nothing.
     */
    @Transactional
    public PaymentResult confirm(String code, String clientIp) {
        Booking booking = lookup.findByCodeOnly(code, clientIp);
        Payment payment = payments.findByBookingId(booking.getId())
                .orElseThrow(() -> new BusinessRuleException(NOT_AWAITING));
        if (payment.getStatus() == PaymentStatus.APPROVED) {
            return PaymentResult.of(booking);
        }
        requireAwaitingPayment(booking);
        switch (gateway.outcomeOf(payment.getExternalId())) {
            case APPROVED -> {
                payment.approve();
                booking.confirmPayment();
            }
            case PENDING -> throw new BusinessRuleException(
                    "El pago todavía no se acreditó. Probá de nuevo en unos minutos.");
            case REJECTED -> throw new BusinessRuleException(
                    "El pago fue rechazado. Podés intentar de nuevo desde Mi reserva.");
        }
        return PaymentResult.of(booking);
    }

    /** Unpaid bookings of the current company whose time ran out. */
    @Transactional(readOnly = true)
    public List<Long> overdueBookingIds() {
        return bookings.findIdsAwaitingPaymentDueBy(BookingStatus.PENDING_PAYMENT, clock.instant());
    }

    /** Expires one unpaid booking and gives its place back. Does nothing if it was paid or cancelled meanwhile. */
    @Transactional
    public boolean expireIfOverdue(Long bookingId) {
        Booking booking = bookings.findById(bookingId).orElse(null);
        if (booking == null || !booking.isPaymentOverdue(clock.instant())) {
            return false;
        }
        booking.expire();
        heldPlaces.release(booking);
        payments.findByBookingId(bookingId)
                .filter(payment -> payment.getStatus() == PaymentStatus.PENDING)
                .ifPresent(Payment::expire);
        return true;
    }

    private void requireAwaitingPayment(Booking booking) {
        if (booking.getStatus() == BookingStatus.EXPIRED || booking.isPaymentOverdue(clock.instant())) {
            throw new BusinessRuleException(OVERDUE);
        }
        if (booking.getStatus() != BookingStatus.PENDING_PAYMENT) {
            throw new BusinessRuleException(NOT_AWAITING);
        }
    }

    /** What the result page shows: nothing about the customer. */
    public record PaymentResult(String bookingCode, BookingStatus status) {
        static PaymentResult of(Booking booking) {
            return new PaymentResult(booking.getCode(), booking.getStatus());
        }
    }
}
