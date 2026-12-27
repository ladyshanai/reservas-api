package com.reservas.api.notification.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import com.reservas.api.common.web.CompanyAddress;
import com.reservas.api.core.booking.service.BookingCreated;
import com.reservas.api.core.company.domain.Company;
import com.reservas.api.core.company.repository.CompanyRepository;
import com.reservas.api.notification.domain.InternationalPhone;
import com.reservas.api.notification.domain.OutgoingMessage;
import com.reservas.api.notification.port.MessageSender;

/**
 * Sends the booking code to the customer's phone, by the channel they chose, so it does not get lost.
 * It runs only once the booking is saved (after commit) and in the background, so the booking never waits
 * for the provider. A failed delivery is logged and nothing else: the code is also shown on screen and
 * the booking can always be looked up.
 */
@Component
public class BookingCodeNotifier {

    private static final Logger log = LoggerFactory.getLogger(BookingCodeNotifier.class);

    private final MessageSender sender;
    private final BookingCodeMessages messages;
    private final CompanyRepository companies;
    private final CompanyAddress addresses;
    private final String countryCode;
    private final String mobilePrefix;

    public BookingCodeNotifier(MessageSender sender, BookingCodeMessages messages, CompanyRepository companies,
                               CompanyAddress addresses,
                               @Value("${app.notifications.default-country-code}") String countryCode,
                               @Value("${app.notifications.mobile-prefix}") String mobilePrefix) {
        this.sender = sender;
        this.messages = messages;
        this.companies = companies;
        this.addresses = addresses;
        this.countryCode = countryCode;
        this.mobilePrefix = mobilePrefix;
    }

    @Async
    @TransactionalEventListener
    public void onBookingCreated(BookingCreated booking) {
        if (!sender.isEnabled()) {
            return;
        }
        InternationalPhone to;
        try {
            to = InternationalPhone.from(booking.phone(), countryCode, mobilePrefix);
        } catch (IllegalArgumentException e) {
            log.warn("No se envió el código de reserva por {}: el teléfono no se puede pasar a formato internacional.",
                    booking.channel());
            return;
        }
        try {
            Company company = companies.findById(booking.companyId()).orElseThrow();
            sender.send(new OutgoingMessage(booking.channel(), to, messages.bookingCode(booking, company.getName(),
                    addresses.webOf(company.getSlug()))));
        } catch (RuntimeException e) {
            // Neither the code nor the full phone go to the log; the provider's message could contain them.
            log.warn("No se pudo enviar el código de reserva por {} a {} ({}).",
                    booking.channel(), to.masked(), e.getClass().getSimpleName());
        }
    }
}
