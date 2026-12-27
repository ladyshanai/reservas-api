package com.reservas.api.payment.service;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.payment.domain.Payment;
import com.reservas.api.payment.domain.PaymentStatus;
import com.reservas.api.payment.port.PaymentGateway;
import com.reservas.api.payment.repository.PaymentRepository;

/** How the payment of each booking stands, for the lists of the panel. One query, whatever the bookings. */
@Service
public class PaymentSummaries {

    private final PaymentRepository payments;
    private final PaymentGateway gateway;

    public PaymentSummaries(PaymentRepository payments, PaymentGateway gateway) {
        this.payments = payments;
        this.gateway = gateway;
    }

    /** How online payments are recorded, apart from the ones the company collected itself. */
    public String onlineProvider() {
        return gateway.provider();
    }

    /** By booking id. Bookings without a payment are left out. */
    @Transactional(readOnly = true)
    public Map<Long, PaymentSummary> of(Collection<Long> bookingIds) {
        if (bookingIds.isEmpty()) {
            return Map.of();
        }
        return payments.findByBookingIdIn(bookingIds).stream()
                .collect(Collectors.toMap(payment -> payment.getBooking().getId(), summary()));
    }

    /** Empty if the booking has no payment. */
    @Transactional(readOnly = true)
    public Optional<PaymentStatus> statusOf(Long bookingId) {
        return payments.findByBookingIdIn(List.of(bookingId)).stream().map(Payment::getStatus).findFirst();
    }

    private Function<Payment, PaymentSummary> summary() {
        String provider = onlineProvider();
        return payment -> {
            boolean online = payment.getProvider().equals(provider);
            return new PaymentSummary(payment.getStatus(), online, online && payment.isRefundable());
        };
    }

    /**
     * @param online     paid through the provider, not collected by the company in cash or by transfer
     * @param refundable the company can give the money back from the panel
     */
    public record PaymentSummary(PaymentStatus status, boolean online, boolean refundable) {
    }
}
