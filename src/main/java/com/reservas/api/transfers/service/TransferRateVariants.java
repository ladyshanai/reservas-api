package com.reservas.api.transfers.service;

import java.util.Arrays;
import java.util.List;

import org.springframework.stereotype.Component;

import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.rate.domain.Rate;
import com.reservas.api.core.rate.service.RateVariants;
import com.reservas.api.transfers.domain.ParcelSize;

/** Parcels have a base price per size; every other offering has a single price. */
@Component
public class TransferRateVariants implements RateVariants {

    private static final List<String> PARCEL_SIZES = Arrays.stream(ParcelSize.values()).map(Enum::name).toList();
    private static final List<String> SINGLE_PRICE = List.of(Rate.STANDARD);

    @Override
    public List<String> of(Offering offering) {
        return ParcelSlotService.PARCEL_OFFERING_CODE.equals(offering.getCode()) ? PARCEL_SIZES : SINGLE_PRICE;
    }
}
