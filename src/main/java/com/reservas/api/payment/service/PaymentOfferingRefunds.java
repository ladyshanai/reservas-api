package com.reservas.api.payment.service;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.reservas.api.core.booking.repository.OfferingBookings;
import com.reservas.api.core.offering.service.OfferingRefunds;
import com.reservas.api.payment.domain.PaymentStatus;
import com.reservas.api.payment.repository.PaymentRepository;

/** Tells the core what each service still has to give back. Runs inside the caller's transaction. */
@Component
public class PaymentOfferingRefunds implements OfferingRefunds {

    private final PaymentRepository payments;
    private final PaymentSummaries summaries;

    public PaymentOfferingRefunds(PaymentRepository payments, PaymentSummaries summaries) {
        this.payments = payments;
        this.summaries = summaries;
    }

    @Override
    public Map<Long, Long> owed() {
        return byOffering(payments.countByOffering(PaymentStatus.TO_REFUND));
    }

    @Override
    public Map<Long, Long> cancelledAndPaid() {
        return byOffering(payments.countCancelledAndPaidByOffering(summaries.onlineProvider()));
    }

    private static Map<Long, Long> byOffering(List<OfferingBookings> counts) {
        return counts.stream().collect(Collectors.toMap(OfferingBookings::offeringId, OfferingBookings::bookings));
    }
}
