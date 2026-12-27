package com.reservas.api.transfers.shared.service;

import java.util.Optional;

import org.springframework.stereotype.Component;

import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.offering.service.ScheduleRules;
import com.reservas.api.transfers.shared.TransferOfferings;

/**
 * Door to door leaves at fixed times, exclusive trips agree theirs and parcels travel with
 * the passengers or on departures of their own, as each company chooses.
 */
@Component
public class TransferScheduleRules implements ScheduleRules {

    @Override
    public ScheduleKind kindOf(Offering offering) {
        return switch (offering.getCode()) {
            case TransferOfferings.PARCEL -> offering.getBaseOffering() == null
                    ? ScheduleKind.CARGO_DEPARTURE : ScheduleKind.SHARED;
            case TransferOfferings.EXCLUSIVE -> ScheduleKind.AGREED_TIME;
            default -> ScheduleKind.FIXED_DEPARTURE;
        };
    }

    @Override
    public Optional<String> baseCodeOf(Offering offering) {
        return TransferOfferings.PARCEL.equals(offering.getCode())
                ? Optional.of(TransferOfferings.DOOR_TO_DOOR) : Optional.empty();
    }
}
