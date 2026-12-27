package com.reservas.api.payment.service;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.exception.ConflictException;
import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.payment.domain.ManualPaymentMethod;
import com.reservas.api.payment.domain.PaymentStatus;
import com.reservas.api.payment.port.PaymentAccountUnavailableException;
import com.reservas.api.payment.port.PaymentGateway;
import com.reservas.api.payment.port.PaymentGateway.Checkout;
import com.reservas.api.payment.port.PaymentGateway.CheckoutRequest;
import com.reservas.api.payment.port.PaymentGateway.PaymentOutcome;
import com.reservas.api.payment.port.PaymentGateway.RefundOutcome;
import com.reservas.api.payment.service.PaymentLedger.PaymentCase;
import com.reservas.api.payment.service.PaymentLedger.PaymentRecord;

/**
 * Payment of fixed-price bookings: start the checkout, confirm the booking once the provider approves
 * the payment or the company records that it was paid directly, and expire the bookings that were not paid in time.
 * Not transactional on purpose: it asks the provider between the short transactions of {@link PaymentLedger},
 * so a slow provider never holds a database connection.
 */
@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    /** Page of the web app the customer comes back to after paying. */
    static final String RETURN_PATH = "/pago/resultado?codigo=";

    private final PaymentLedger ledger;
    private final PaymentGateway gateway;
    private final Clock clock;
    private final Duration processingGrace;

    public PaymentService(PaymentLedger ledger, PaymentGateway gateway, Clock clock,
                          @Value("${app.payments.processing-minutes}") long processingMinutes) {
        this.ledger = ledger;
        this.gateway = gateway;
        this.clock = clock;
        this.processingGrace = Duration.ofMinutes(processingMinutes);
    }

    /**
     * Page where the customer pays a booking. A checkout still open is used again, so there are never two to pay.
     *
     * @param browserKey proves that the customer may manage the booking
     * @param email      where the provider sends the receipt, if the booking has no email
     * @param webAddress website of the company, where the customer comes back
     */
    public String checkout(String code, @Nullable String browserKey, @Nullable String email, String webAddress) {
        PaymentCase found = ledger.awaitingOnline(code, browserKey);
        String resultPage = RETURN_PATH + found.code();
        Optional<PaymentRecord> started = onlinePayment(found);
        if (started.isPresent() && started.get().checkoutUrl() != null) {
            PaymentOutcome outcome = previousOutcome(started.get());
            if (outcome == PaymentOutcome.OPEN) {
                return started.get().checkoutUrl();
            }
            if (outcome != PaymentOutcome.CLOSED && outcome != PaymentOutcome.REFUNDED) {
                // Already paid, or being reviewed: the result page tells the customer.
                settle(found, outcome);
                return resultPage;
            }
        }
        Checkout checkout = gateway.createCheckout(new CheckoutRequest(found.code(),
                found.offeringName() + " - reserva " + found.code(), found.price(), PaymentLedger.CURRENCY,
                found.customerEmail() != null ? found.customerEmail() : email, webAddress, resultPage,
                found.dueAt()));
        ledger.startCheckout(found.bookingId(), externalIdOf(found), gateway.provider(), checkout);
        return checkout.checkoutUrl();
    }

    /** An account is disconnected only once its checkouts are closed: then a new one starts, if there is another. */
    private PaymentOutcome previousOutcome(PaymentRecord started) {
        try {
            return gateway.outcomeOf(started.charge());
        } catch (PaymentAccountUnavailableException e) {
            return PaymentOutcome.CLOSED;
        }
    }

    /**
     * The customer is back from the payment page: ask the provider and confirm the booking if the payment
     * was approved. Coming back proves nothing: the booking is confirmed only on the provider's word.
     * Only for a browser that may manage the booking, so nobody else can make us ask the provider again and again;
     * the others see the status we already know (see BookingLookup). Calling it again after a success changes nothing.
     * A payment under review answers with the booking still waiting for it.
     */
    public PaymentResult confirm(String code, @Nullable String browserKey) {
        PaymentCase found = ledger.find(code, browserKey);
        PaymentRecord payment = found.payment();
        if (payment == null) {
            throw new BusinessRuleException(PaymentLedger.NOT_AWAITING);
        }
        if (!found.isAwaitingPayment()) {
            return resultOfClosedCase(found);
        }
        if (onlinePayment(found).isEmpty()) {
            throw new BusinessRuleException(PaymentLedger.NOT_AWAITING);
        }
        // Out of time, the checkout is closed for good, unless it was paid just before.
        PaymentOutcome outcome = found.overdue()
                ? gateway.close(payment.charge())
                : gateway.outcomeOf(payment.charge());
        PaymentCase settled = settle(found, outcome);
        return switch (outcome) {
            case APPROVED -> resultOfClosedCase(settled);
            case IN_PROCESS -> PaymentResult.of(settled);
            case OPEN -> throw new BusinessRuleException(
                    "Todavía no recibimos el pago. Podés pagar desde Mis reservas.");
            case CLOSED, REFUNDED, DISPUTED -> throw new BusinessRuleException(found.overdue()
                    ? PaymentLedger.OVERDUE
                    : "El pago no se completó. Podés intentar de nuevo desde Mis reservas.");
        };
    }

    private static PaymentResult resultOfClosedCase(PaymentCase found) {
        if (found.payment().status() == PaymentStatus.APPROVED) {
            return PaymentResult.of(found);
        }
        if (found.payment().status() == PaymentStatus.TO_REFUND) {
            throw new BusinessRuleException("Tu pago llegó cuando la reserva ya no estaba disponible. "
                    + "La empresa te tiene que devolver el dinero: comunicate con ella.");
        }
        throw new BusinessRuleException(found.bookingStatus() == BookingStatus.EXPIRED
                ? PaymentLedger.OVERDUE : PaymentLedger.NOT_AWAITING);
    }

    /**
     * The provider gave notice about one of its payments. The notice itself proves nothing: it only makes us ask.
     * A payment we do not know is ignored.
     */
    public void refresh(String externalId) {
        Optional<PaymentCase> found = ledger.findByExternalId(externalId)
                .filter(payment -> onlinePayment(payment).isPresent());
        if (found.isEmpty()) {
            log.info("Aviso de un pago que no corresponde a ninguna reserva.");
            return;
        }
        settle(found.get(), gateway.outcomeOf(found.get().payment().charge()));
    }

    /**
     * The company collected the whole price itself (cash or transfer): the booking is confirmed on the word of
     * the admin, who stays on record. Only for bookings still waiting for their payment, and in time.
     * An online checkout still open is closed first, so the customer cannot pay twice.
     */
    public PaymentResult recordManual(Long bookingId, ManualPaymentMethod method, Long adminId) {
        PaymentCase found = ledger.awaiting(bookingId);
        onlinePayment(found).ifPresent(payment -> requireNotPaidOnline(found, payment));
        return PaymentResult.of(ledger.collect(bookingId, externalIdOf(found), method, adminId));
    }

    private void requireNotPaidOnline(PaymentCase found, PaymentRecord payment) {
        PaymentOutcome outcome = gateway.close(payment.charge());
        settle(found, outcome);
        switch (outcome) {
            case APPROVED, DISPUTED -> throw new ConflictException(
                    "El cliente ya pagó esta reserva con Mercado Pago. No registres el cobro.");
            case OPEN, IN_PROCESS -> throw new ConflictException(
                    "El cliente está pagando con Mercado Pago. Esperá unos minutos antes de registrar el cobro.");
            case CLOSED, REFUNDED -> {
                // Nobody can pay it online any more.
            }
        }
    }

    /**
     * The company gives the whole amount of an online payment back. Only when it owes it: the payment came too late,
     * or the booking was cancelled.
     */
    public PaymentStatus refund(Long bookingId, Long adminId) {
        PaymentCase found = ledger.find(bookingId).orElseThrow(() -> new NotFoundException("La reserva no existe."));
        PaymentRecord payment = onlinePayment(found).filter(PaymentRecord::refundable)
                .orElseThrow(() -> new BusinessRuleException("Esta reserva no tiene un pago online para devolver."));
        RefundOutcome outcome = gateway.refund(payment.charge());
        if (outcome == RefundOutcome.REFUSED) {
            throw new ConflictException("Mercado Pago no aceptó la devolución. Revisá que la cuenta tenga saldo y que "
                    + "no haya otra devolución en curso ni hayan pasado 180 días desde el pago.");
        }
        return recordRefund(found, outcome, adminId).payment().status();
    }

    /** The provider may give notice of the refund at this very moment: the money already went back, so it insists. */
    private PaymentCase recordRefund(PaymentCase found, RefundOutcome outcome, Long adminId) {
        String externalId = found.payment().charge().externalId();
        try {
            return ledger.refund(found.bookingId(), externalId, outcome, adminId);
        } catch (OptimisticLockingFailureException e) {
            return ledger.refund(found.bookingId(), externalId, outcome, adminId);
        }
    }

    /**
     * The booking was cancelled, or the company is leaving the account: its checkout is closed. If the customer paid
     * the cancelled one anyway, the money goes back.
     *
     * @return false if it may still be paid
     */
    public boolean closeCheckout(Long bookingId) {
        PaymentCase found = ledger.find(bookingId).orElse(null);
        Optional<PaymentRecord> pending = found == null ? Optional.empty()
                : onlinePayment(found).filter(payment -> payment.status() == PaymentStatus.PENDING);
        if (pending.isEmpty()) {
            return true;
        }
        try {
            PaymentOutcome outcome = gateway.close(pending.get().charge());
            settle(found, outcome);
            return isDecided(outcome);
        } catch (PaymentAccountUnavailableException e) {
            // It expires by itself, but someone may pay it before.
            ledger.markOutcome(bookingId, true);
            throw e;
        }
    }

    /**
     * Asks again about the payments nobody could tell the end of, now that their account answers. The ones that were
     * paid are left to be refunded.
     */
    public void askAgain() {
        for (Long bookingId : ledger.bookingsToAskAgain()) {
            ledger.find(bookingId).ifPresent(found -> {
                PaymentOutcome outcome = gateway.outcomeOf(found.payment().charge());
                settle(found, outcome);
                if (isDecided(outcome)) {
                    ledger.markOutcome(bookingId, false);
                }
            });
        }
    }

    private static boolean isDecided(PaymentOutcome outcome) {
        return outcome != PaymentOutcome.OPEN && outcome != PaymentOutcome.IN_PROCESS;
    }

    /** Unpaid bookings of the current company whose time ran out. */
    public List<Long> overdueBookingIds() {
        return ledger.overdueBookingIds();
    }

    /**
     * Expires one unpaid booking and gives its place back. Its checkout is closed first: if the customer paid just
     * in time the booking is confirmed instead, and if the provider is still reviewing the payment it waits a while.
     */
    public boolean expireIfOverdue(Long bookingId) {
        Optional<PaymentCase> overdue = ledger.find(bookingId).filter(PaymentCase::overdue);
        if (overdue.isEmpty()) {
            return false;
        }
        PaymentCase found = overdue.get();
        Optional<PaymentRecord> online = onlinePayment(found);
        if (online.isPresent()) {
            boolean waitedEnough = found.isOverdueFor(processingGrace, clock.instant());
            try {
                PaymentOutcome outcome = gateway.close(online.get().charge());
                settle(found, outcome);
                if (!isDecided(outcome) && !waitedEnough) {
                    return false;
                }
            } catch (PaymentAccountUnavailableException e) {
                // Its account may never come back: the place cannot wait for it. The checkout expired by itself.
                return waitedEnough && ledger.expireIfOverdue(bookingId, true);
            }
        }
        return ledger.expireIfOverdue(bookingId, false);
    }

    private PaymentCase settle(PaymentCase found, PaymentOutcome outcome) {
        PaymentCase settled = ledger.settle(found.bookingId(), found.payment().charge().externalId(), outcome);
        if (settled.payment().status() == PaymentStatus.TO_REFUND
                && found.payment().status() != PaymentStatus.TO_REFUND) {
            log.warn("Pago aprobado con la reserva {} ya cerrada: hay que devolverlo.", found.bookingId());
        }
        return settled;
    }

    /** The payment of a booking, if it was started at the provider in use (not collected by the company). */
    private Optional<PaymentRecord> onlinePayment(PaymentCase found) {
        return Optional.ofNullable(found.payment())
                .filter(payment -> payment.provider().equals(gateway.provider()));
    }

    private static @Nullable String externalIdOf(PaymentCase found) {
        return found.payment() == null ? null : found.payment().charge().externalId();
    }

    /** What the result page shows: nothing about the customer. */
    public record PaymentResult(String bookingCode, BookingStatus status) {
        static PaymentResult of(PaymentCase found) {
            return new PaymentResult(found.code(), found.bookingStatus());
        }
    }
}
