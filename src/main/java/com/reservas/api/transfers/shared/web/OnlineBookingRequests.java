package com.reservas.api.transfers.shared.web;

import java.util.UUID;
import java.util.function.Function;

import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;

import com.reservas.api.common.phone.PhoneFormat;
import com.reservas.api.common.web.ClientIp;
import com.reservas.api.common.web.RetrySecret;
import com.reservas.api.core.booking.web.dto.CustomerRequest;
import com.reservas.api.core.bookingaccess.web.BrowserKeyCookie;
import com.reservas.api.transfers.shared.service.CustomerBooking;
import com.reservas.api.transfers.shared.service.CustomerBookingResponses;
import com.reservas.api.transfers.shared.service.NewBooking;
import com.reservas.api.transfers.shared.service.OnlineBookings;
import com.reservas.api.transfers.shared.service.OnlineBookings.BookedOnline;
import com.reservas.api.transfers.shared.service.OnlineBookings.Browser;
import com.reservas.api.transfers.shared.web.dto.CustomerBookingResponse;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * What every public booking request has in common, whatever it books. Each new booking answers with its code, which
 * only names it, and gives the browser the private key that lets it manage the booking later
 * (see {@link BrowserKeyCookie}).
 */
@Component
public class OnlineBookingRequests {

    private final OnlineBookings onlineBookings;
    private final CustomerBookingResponses responses;
    private final BrowserKeyCookie cookie;
    private final PhoneFormat phones;

    public OnlineBookingRequests(OnlineBookings onlineBookings, CustomerBookingResponses responses,
                                 BrowserKeyCookie cookie, PhoneFormat phones) {
        this.onlineBookings = onlineBookings;
        this.responses = responses;
        this.cookie = cookie;
        this.phones = phones;
    }

    /** @param service makes the booking of its kind */
    public CustomerBookingResponse book(CustomerRequest customer, @Nullable UUID requestId, HttpServletRequest http,
                                        HttpServletResponse response, Function<NewBooking, CustomerBooking> service) {
        NewBooking request = new NewBooking(customer.toCustomer(phones), ClientIp.networkOf(http), customer.channel(),
                requestId);
        BookedOnline booked = onlineBookings.book(request, new Browser(cookie.read(http), retrySecretOf(http)), service);
        cookie.write(http, response, booked.browserKey());
        return responses.of(booked.booking());
    }

    /** One that does not look random is ignored: the booking is made, but a repeated request will not be recognized. */
    private static @Nullable String retrySecretOf(HttpServletRequest http) {
        String secret = http.getHeader(RetrySecret.HEADER);
        return secret != null && secret.matches(RetrySecret.FORMAT) ? secret : null;
    }
}
