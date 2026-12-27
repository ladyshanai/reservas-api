package com.reservas.api.core.bookingaccess.web;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.common.web.ClientIp;
import com.reservas.api.common.web.PublicApi;
import com.reservas.api.core.booking.service.BookingLookup;
import com.reservas.api.core.bookingaccess.service.AccessCodes;
import com.reservas.api.core.bookingaccess.service.BookingAccesses;
import com.reservas.api.core.bookingaccess.web.dto.AccessCodeResponse;
import com.reservas.api.core.bookingaccess.web.dto.BookingLookupRequest;
import com.reservas.api.core.bookingaccess.web.dto.BookingSummaryResponse;
import com.reservas.api.core.bookingaccess.web.dto.RedeemAccessCodeRequest;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

/** What a booking code shows to anyone, and how a browser gets, shares and gives up access to a booking. */
@RestController
@RequestMapping(PublicApi.BASE)
public class PublicBookingAccessController {

    private final BookingLookup lookup;
    private final BookingAccesses accesses;
    private final AccessCodes accessCodes;
    private final BrowserKeyCookie cookie;

    public PublicBookingAccessController(BookingLookup lookup, BookingAccesses accesses, AccessCodes accessCodes,
                                         BrowserKeyCookie cookie) {
        this.lookup = lookup;
        this.accesses = accesses;
        this.accessCodes = accessCodes;
        this.cookie = cookie;
    }

    /** Current status of a booking, for anyone with its code. */
    @PostMapping("/booking-lookups")
    public BookingSummaryResponse lookUp(@Valid @RequestBody BookingLookupRequest request, HttpServletRequest http) {
        return BookingSummaryResponse.from(lookup.find(request.code(), ClientIp.networkOf(http)));
    }

    /** Bookings this browser may manage. */
    @GetMapping("/bookings")
    public List<BookingSummaryResponse> bookings(HttpServletRequest http) {
        return accesses.bookingsOf(cookie.read(http)).stream().map(BookingSummaryResponse::from).toList();
    }

    /** "Usar en otro dispositivo": a code to type there. */
    @PostMapping("/bookings/{code}/access-codes")
    @ResponseStatus(HttpStatus.CREATED)
    public AccessCodeResponse issueAccessCode(@PathVariable String code, HttpServletRequest http) {
        return AccessCodeResponse.from(accessCodes.issueForAnotherDevice(code, cookie.read(http)));
    }

    /** Uses an access code: from now on this browser may manage the booking. */
    @PostMapping("/bookings/{code}/accesses")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void redeemAccessCode(@PathVariable String code, @Valid @RequestBody RedeemAccessCodeRequest request,
                                 HttpServletRequest http, HttpServletResponse response) {
        cookie.write(http, response,
                accessCodes.redeem(code, request.accessCode(), cookie.read(http), ClientIp.networkOf(http)));
    }

    /** "Olvidar en este dispositivo". */
    @DeleteMapping("/bookings/{code}/accesses/current")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void forget(@PathVariable String code, HttpServletRequest http) {
        accesses.forget(code, cookie.read(http));
    }
}
