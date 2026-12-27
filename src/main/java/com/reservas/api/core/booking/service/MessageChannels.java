package com.reservas.api.core.booking.service;

import java.util.List;

import com.reservas.api.core.booking.domain.ContactChannel;

/** Which automatic messages the current company really sends its customers. */
public interface MessageChannels {

    /** The channels a customer can choose, in the order to offer them; empty when no message is sent. */
    List<ContactChannel> available();
}
