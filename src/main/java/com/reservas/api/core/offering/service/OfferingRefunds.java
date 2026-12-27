package com.reservas.api.core.offering.service;

import java.util.Map;

/**
 * Money of its customers that a service still has. The payment module knows it; the core only asks, so it does not
 * depend on it. By offering id; the ones with nothing are left out.
 */
public interface OfferingRefunds {

    /** Payments that came too late: they must be given back. */
    Map<Long, Long> owed();

    /** Cancelled bookings paid online and not refunded: it is up to the company. */
    Map<Long, Long> cancelledAndPaid();
}
