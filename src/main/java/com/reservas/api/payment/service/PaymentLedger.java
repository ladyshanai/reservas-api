package com.reservas.api.payment.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.exception.ConflictException;
import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.core.booking.repository.BookingRepository;
import com.reservas.api.core.booking.service.BookingLookup;
import com.reservas.api.core.booking.service.HeldPlaceRelease;
import com.reservas.api.payment.domain.ManualPaymentMethod;
import com.reservas.api.payment.domain.Payment;
import com.reservas.api.payment.domain.PaymentStatus;
import com.reservas.api.payment.port.PaymentGateway.Charge;
import com.reservas.api.payment.port.PaymentGateway.Checkout;
import com.reservas.api.payment.port.PaymentGateway.PaymentOutcome;
import com.reservas.api.payment.port.PaymentGateway.RefundOutcome;
import com.reservas.api.payment.repository.PaymentRepository;

/**
 * What the database knows about payments. Each method is one short transaction and none talks to the provider:
 * {@link PaymentService} asks it in between. That is why every change checks again what it was based on.
 */
@Service
public class PaymentLedger {

    static final String CURRENCY = "ARS";
    static final String NOT_AWAITING = "La reserva no está esperando un pago.";
    static final String OVERDUE = "Se venció el tiempo para pagar. Hacé una nueva reserva.";

    private static final String CHANGED = "El pago cambió mientras lo procesábamos. Probá de nuevo.";

    private final BookingLookup lookup;
    private final BookingRepository bookings;
    private final PaymentRepository payments;
    private final HeldPlaceRelease heldPlaces;
    private final Clock clock;

    public PaymentLedger(BookingLookup lookup, BookingRepository bookings, PaymentRepository payments,
                         HeldPlaceRelease heldPlaces, Clock clock) {
        this.lookup = lookup;
        this.bookings = bookings;
        this.payments = payments;
        this.heldPlaces = heldPlaces;
        this.clock = clock;
    }

    /** A booking its customer can pay now. Code and phone prove it is theirs. */
    @Transactional(readOnly = true)
    public PaymentCase awaiting(String code, String phone, String clientIp) {
        Booking booking = lookup.find(code, phone, clientIp);
        requireAwaitingPayment(booking);
        return caseOf(booking);
    }

    /** A booking the company can collect now. */
    @Transactional(readOnly = true)
    public PaymentCase awaiting(Long bookingId) {
        Booking booking = bookings.findById(bookingId)
                .orElseThrow(() -> new NotFoundException("La reserva no existe."));
        requireAwaitingPayment(booking);
        return caseOf(booking);
    }

    /** Only the code is needed: what comes out of here says nothing about the customer. */
    @Transactional(readOnly = true)
    public PaymentCase findByCode(String code, String clientIp) {
        return caseOf(lookup.findByCodeOnly(code, clientIp));
    }

    @Transactional(readOnly = true)
    public Optional<PaymentCase> find(Long bookingId) {
        return bookings.findById(bookingId).map(this::caseOf);
    }

    @Transactional(readOnly = true)
    public Optional<PaymentCase> findByExternalId(String externalId) {
        return payments.findByExternalId(externalId).map(payment -> caseOf(payment.getBooking()));
    }

    /**
     * Keeps a checkout just created at the provider.
     *
     * @param replacedExternalId the payment it replaces, already closed; null if there was none. If it is another
     *                           one by now, someone else opened a checkout meanwhile and that one stays
     */
    @Transactional
    public void startCheckout(Long bookingId, @Nullable String replacedExternalId, String provider,
                              Checkout checkout) {
        Booking booking = bookings.findById(bookingId).orElseThrow();
        requireAwaitingPayment(booking);
        Payment payment = payments.findByBookingId(bookingId).orElseGet(() -> new Payment(booking, CURRENCY));
        if (!Objects.equals(payment.getExternalId(), replacedExternalId)) {
            throw new ConflictException(CHANGED);
        }
        payment.startCheckout(provider, checkout.externalId(), checkout.checkoutUrl());
        payments.save(payment);
    }

    /**
     * Writes down what the provider said about a checkout. An approved payment confirms its booking only if it is
     * still waiting for it: otherwise its place may already be someone else's, and the money goes back.
     * The same answer twice changes nothing.
     */
    @Transactional
    public PaymentCase settle(Long bookingId, String externalId, PaymentOutcome outcome) {
        Payment payment = current(bookingId, externalId);
        Booking booking = payment.getBooking();
        switch (outcome) {
            case APPROVED -> {
                if (!payment.wasCollected()) {
                    collectOnline(payment, booking);
                }
            }
            case REFUNDED -> {
                if (payment.wasCollected() && payment.getStatus() != PaymentStatus.REFUNDED) {
                    payment.refund(clock.instant());
                }
            }
            case DISPUTED -> {
                if (payment.getStatus() == PaymentStatus.APPROVED || payment.getStatus() == PaymentStatus.TO_REFUND) {
                    payment.dispute();
                }
            }
            case OPEN, IN_PROCESS, CLOSED -> {
                // Nothing was paid: the booking keeps waiting until its time runs out.
            }
        }
        return caseOf(booking);
    }

    private static void collectOnline(Payment payment, Booking booking) {
        if (booking.getStatus() == BookingStatus.PENDING_PAYMENT) {
            payment.approve();
            booking.confirmPayment();
        } else {
            payment.oweRefund();
        }
    }

    /**
     * The company collected the whole price itself (cash or transfer). The admin stays on record.
     *
     * @param closedExternalId the online checkout that was closed before; null if there was none
     */
    @Transactional
    public PaymentCase collect(Long bookingId, @Nullable String closedExternalId, ManualPaymentMethod method,
                               Long adminId) {
        Booking booking = bookings.findById(bookingId).orElseThrow();
        requireAwaitingPayment(booking);
        booking.confirmPayment();
        // Before writing the payment: if someone else got here first, this one stops with a 409.
        bookings.flush();
        Payment payment = payments.findByBookingId(bookingId).orElseGet(() -> new Payment(booking, CURRENCY));
        if (payment.getCheckoutUrl() != null && !payment.getExternalId().equals(closedExternalId)) {
            throw new ConflictException("El cliente acaba de abrir el pago con Mercado Pago. Probá de nuevo.");
        }
        payment.collect(method, adminId);
        payments.save(payment);
        return caseOf(booking);
    }

    /** Writes down a refund the admin asked for and the provider accepted, done or still in process. */
    @Transactional
    public PaymentCase refund(Long bookingId, String externalId, RefundOutcome outcome, Long adminId) {
        Payment payment = current(bookingId, externalId);
        payment.refundRequestedBy(adminId);
        if (outcome == RefundOutcome.DONE && payment.getStatus() != PaymentStatus.REFUNDED) {
            payment.refund(clock.instant());
        }
        return caseOf(payment.getBooking());
    }

    /** The payment of a booking, if it is still the one the provider was asked about. */
    private Payment current(Long bookingId, String externalId) {
        return payments.findByBookingId(bookingId)
                .filter(found -> found.getExternalId().equals(externalId))
                .orElseThrow(() -> new ConflictException(CHANGED));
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

    private PaymentCase caseOf(Booking booking) {
        PaymentRecord record = payments.findByBookingId(booking.getId())
                .map(payment -> new PaymentRecord(payment.getProvider(), payment.getStatus(), payment.isRefundable(),
                        payment.getCheckoutUrl(),
                        new Charge(payment.getExternalId(), booking.getCode(), payment.getAmount(),
                                payment.getCurrency())))
                .orElse(null);
        return new PaymentCase(booking.getId(), booking.getCode(), booking.getStatus(),
                booking.getOffering().getName(), booking.getAppliedPrice(), booking.getCustomer().getEmail(),
                booking.getPaymentDueAt(), booking.isPaymentOverdue(clock.instant()), record);
    }

    /** A copy of a booking and its payment, to work with once the transaction is over. */
    public record PaymentCase(Long bookingId, String code, BookingStatus bookingStatus, String offeringName,
                              BigDecimal price, @Nullable String customerEmail, Instant dueAt, boolean overdue,
                              @Nullable PaymentRecord payment) {

        boolean isAwaitingPayment() {
            return bookingStatus == BookingStatus.PENDING_PAYMENT;
        }

        boolean isOverdueFor(Duration grace, Instant now) {
            return overdue && !now.isBefore(dueAt.plus(grace));
        }
    }

    public record PaymentRecord(String provider, PaymentStatus status, boolean refundable, @Nullable String checkoutUrl, Charge charge) {
    }
}
