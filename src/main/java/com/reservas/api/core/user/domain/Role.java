package com.reservas.api.core.user.domain;

/** Only the company's staff has an account: customers book without one. What each may do is in SecurityConfig. */
public enum Role {
    /** Everything in the panel of the company. */
    ADMIN,
    /** The daily work: bookings, parcels and payments received. Neither settings, nor refunds, nor the team. */
    OPERATOR
}
