package com.reservas.api.core.offering.web.dto;

import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.offering.domain.PricingMode;

public record OfferingResponse(Long id, String code, String name, PricingMode pricingMode) {

    public static OfferingResponse from(Offering offering) {
        return new OfferingResponse(offering.getId(), offering.getCode(), offering.getName(),
                offering.getPricingMode());
    }
}
