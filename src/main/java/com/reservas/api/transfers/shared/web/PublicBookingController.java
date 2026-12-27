package com.reservas.api.transfers.shared.web;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.common.web.PublicApi;
import com.reservas.api.core.bookingaccess.web.BrowserKeyCookie;
import com.reservas.api.transfers.shared.service.CustomerBookingResponses;
import com.reservas.api.transfers.shared.service.CustomerBookingService;
import com.reservas.api.transfers.shared.service.MyBookings;
import com.reservas.api.transfers.shared.web.dto.CustomerBookingResponse;
import com.reservas.api.transfers.shared.web.dto.MyBookingResponse;
import com.reservas.api.transfers.shared.web.dto.UpdateCustomerBookingRequest;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

/** Customers manage a booking of any kind without an account, from a browser that has access to it. */
@RestController
@RequestMapping(PublicApi.BASE)
public class PublicBookingController {

    private final MyBookings myBookings;
    private final CustomerBookingService customerBookings;
    private final CustomerBookingResponses responses;
    private final BrowserKeyCookie cookie;

    public PublicBookingController(MyBookings myBookings, CustomerBookingService customerBookings,
                                   CustomerBookingResponses responses, BrowserKeyCookie cookie) {
        this.myBookings = myBookings;
        this.customerBookings = customerBookings;
        this.responses = responses;
        this.cookie = cookie;
    }

    /** "Mis reservas": the bookings this browser may manage. */
    @GetMapping("/bookings")
    public List<MyBookingResponse> bookings(HttpServletRequest http) {
        return myBookings.of(cookie.read(http));
    }

    /** The whole booking, only for a browser that may manage it. */
    @GetMapping("/bookings/{code}")
    public CustomerBookingResponse find(@PathVariable String code, HttpServletRequest http) {
        return responses.of(customerBookings.find(code, cookie.read(http)));
    }

    /** Cancel, or answer a quote (CONFIRMED accepts it, REJECTED turns it down). */
    @PatchMapping("/bookings/{code}")
    public CustomerBookingResponse changeStatus(@PathVariable String code,
                                               @Valid @RequestBody UpdateCustomerBookingRequest request,
                                               HttpServletRequest http) {
        return responses.of(
                customerBookings.changeStatus(code, cookie.read(http), request.status()));
    }
}
