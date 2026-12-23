package com.reservas.api.transfers.web.dto;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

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

    public record Departure(AdminSlotResponse slot, String offeringName) {
    }

    public record Trip(Long id, LocalTime departureTime, int passengers, String originAddress,
                       String destinationAddress) {
    }

    /**
     * Accumulated work, whatever its date. "Late" parcels and "unfinished" trips are the ones whose day already
     * passed. The "first" dates are null when there is nothing to show. Refunds are payments that came too late:
     * whether to refund a paid booking that was cancelled is up to the company.
     */
    public record Pending(long parcelsToQuote, long doorToDoorPayments, LocalDate firstDoorToDoorPaymentDate,
                          long exclusiveTripPayments, long doorToDoorRefunds, LocalDate firstDoorToDoorRefundDate,
                          long exclusiveTripRefunds, long lateParcelPickups, long lateParcelDeliveries,
                          long unfinishedTrips, long tripsToReview, List<OfferingRef> offeringsWithoutRate) {
    }

    public record OfferingRef(Long id, String name) {

        public static OfferingRef from(Offering offering) {
            return new OfferingRef(offering.getId(), offering.getName());
        }
    }
}
