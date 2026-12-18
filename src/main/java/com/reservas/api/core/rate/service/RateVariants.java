package com.reservas.api.core.rate.service;

import java.util.List;

import com.reservas.api.core.offering.domain.Offering;

/**
 * Options an offering is priced by (e.g. parcel sizes). The business modules know them; the rate
 * module only asks, so it does not depend on any module.
 */
public interface RateVariants {

    /** Variants that can have a rate, in the order they are shown. Never empty. */
    List<String> of(Offering offering);
}
