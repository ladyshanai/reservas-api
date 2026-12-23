package com.reservas.api.core.rate.repository;

/** An option of an offering that has a price. */
public record PricedVariant(Long offeringId, String variant) {
}
