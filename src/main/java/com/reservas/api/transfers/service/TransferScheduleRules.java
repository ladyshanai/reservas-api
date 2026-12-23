package com.reservas.api.transfers.service;

import org.springframework.stereotype.Component;

import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.offering.service.ScheduleRules;

/** Door to door leaves at fixed times, exclusive trips agree theirs and parcels travel with the passengers. */
@Component
public class TransferScheduleRules implements ScheduleRules {

    @Override
    public ScheduleKind kindOf(Offering offering) {
        return switch (offering.getCode()) {
            case ParcelSlotService.PARCEL_OFFERING_CODE -> ScheduleKind.SHARED;
            case ExclusiveTripService.EXCLUSIVE_OFFERING_CODE -> ScheduleKind.AGREED_TIME;
            default -> ScheduleKind.FIXED_DEPARTURE;
        };
    }
}
