package com.reservas.api.core.offering.web.dto;

import org.jspecify.annotations.Nullable;

import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.offering.domain.Offering.OfferingBookingRules;
import com.reservas.api.core.offering.domain.OfferingStatus;
import com.reservas.api.core.offering.domain.PricingMode;
import com.reservas.api.core.offering.service.OfferingStatusService.ManagedOffering;

/**
 * A service as the panel manages it. The counts are what it still has to finish (see ManagedOffering).
 *
 * @param description         null while the website uses its general text
 * @param baseOfferingId      the service whose departures it travels on; null if it has its own
 * @param shareableOfferingId the one it could travel on; null if it cannot choose
 * @param bookingRules        null if it uses those of its base service
 */
public record ManagedOfferingResponse(Long id, String code, String name, @Nullable String description,
                                      PricingMode pricingMode,
                                      @Nullable Long baseOfferingId,
                                      @Nullable Long shareableOfferingId, OfferingStatus status, long unfinishedBookings,
                                      long owedRefunds, long cancelledAndPaid,
                                      @Nullable OfferingBookingRules bookingRules) {

    public static ManagedOfferingResponse from(ManagedOffering managed) {
        Offering offering = managed.offering();
        return new ManagedOfferingResponse(offering.getId(), offering.getCode(), offering.getName(),
                offering.getDescription(), offering.getPricingMode(),
                offering.getBaseOffering() == null ? null : offering.getBaseOffering().getId(),
                managed.shareable() == null ? null : managed.shareable().getId(),
                offering.getStatus(), managed.unfinishedBookings(), managed.owedRefunds(),
                managed.cancelledAndPaid(), offering.getBaseOffering() == null ? offering.bookingRules() : null);
    }
}
