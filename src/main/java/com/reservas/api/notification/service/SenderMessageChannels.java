package com.reservas.api.notification.service;

import java.util.List;

import org.springframework.stereotype.Component;

import com.reservas.api.core.booking.domain.ContactChannel;
import com.reservas.api.core.booking.service.MessageChannels;
import com.reservas.api.notification.port.MessageSender;

/**
 * Every company gets the channels of the provider of the platform. If one day a company or a plan can turn them off,
 * the rule goes here.
 */
@Component
public class SenderMessageChannels implements MessageChannels {

    private final MessageSender sender;

    public SenderMessageChannels(MessageSender sender) {
        this.sender = sender;
    }

    @Override
    public List<ContactChannel> available() {
        return sender.channels();
    }
}
