package com.reservas.api.core.offering.domain;

public enum PricingMode {
    /** Price taken from the rate in force when booking. */
    FIXED,
    /** The administrator quotes each request. */
    QUOTED
}
