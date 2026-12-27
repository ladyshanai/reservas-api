package com.reservas.api.transfers.shared.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import org.springframework.lang.Nullable;

import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.company.domain.PaymentMethod;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.slot.web.dto.AdminSlotResponse;

/** The company's home page: what happens today and what is still waiting for someone. */
public record DashboardResponse(LocalDate date, Today today, Pending pending) {

    /**
     * Only today. {@code departureCount} and {@code confirmedPassengers} add door to door and exclusive trips;
     * cancelled departures are listed but not counted.
     */
    public record Today(int departureCount, int confirmedPassengers, List<Departure> departures,
                        List<Trip> exclusiveTrips) {
    }

    public record Departure(AdminSlotResponse slot, String offeringCode, String offeringName) {
    }

    public record Trip(Long id, LocalTime departureTime, int passengers, String originAddress,
                       String destinationAddress) {
    }

    /**
     * Accumulated work, whatever its date. "Late" parcels and "unfinished" trips are the ones whose day already
     * passed. The "first" dates are null when there is nothing to show. Refunds are payments that came too late.
     * "Cancelled paid" are cancelled bookings paid online and not refunded: whether to refund them is up to the company.
     * {@code paymentAccountToReconnect}: nobody can pay online until the company connects its account again.
     */
    public record Pending(long parcelsToQuote, long doorToDoorPayments, LocalDate firstDoorToDoorPaymentDate,
                          long exclusiveTripPayments, long doorToDoorRefunds, LocalDate firstDoorToDoorRefundDate,
                          long exclusiveTripRefunds, long doorToDoorCancelledPaid,
                          LocalDate firstDoorToDoorCancelledPaidDate, long exclusiveTripCancelledPaid,
                          long lateParcelPickups, long lateParcelDeliveries, long unfinishedTrips, long tripsToReview,
                          List<OfferingRef> offeringsWithoutRate, List<DirectPayment> directPayments,
                          boolean paymentAccountToReconnect) {
    }

    /**
     * A booking whose payment the company has to record before it expires. The first ones to expire.
     *
     * @param method null if the company made the booking
     */
    public record DirectPayment(Long bookingId, String offeringCode, LocalDate date, String customerName,
                                BigDecimal amount, @Nullable PaymentMethod method, Instant dueAt) {

        public static DirectPayment from(Booking booking) {
            return new DirectPayment(booking.getId(), booking.getOffering().getCode(), booking.getDate(),
                    booking.getCustomer().getName(), booking.getAppliedPrice(), booking.getPaymentMethod(),
                    booking.getPaymentDueAt());
        }
    }

    public record OfferingRef(Long id, String name) {

        public static OfferingRef from(Offering offering) {
            return new OfferingRef(offering.getId(), offering.getName());
        }
    }
}
