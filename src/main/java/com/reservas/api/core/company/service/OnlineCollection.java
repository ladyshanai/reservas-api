package com.reservas.api.core.company.service;

/** What the core needs to know from the payments: whether the current company has where to collect online. */
public interface OnlineCollection {

    boolean isReady();
}
