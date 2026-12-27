package com.reservas.api.core.offering.domain;

public enum OfferingStatus {
    /** On the web and in the panel, taking bookings. */
    ENABLED,
    /** Takes no new bookings, but the ones it has go on: the panel keeps working for it. */
    CLOSING,
    /** As if the company did not have it. Its schedules, prices and history are kept. */
    DISABLED
}
