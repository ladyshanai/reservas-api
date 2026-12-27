package com.reservas.api.transfers.exclusive.web;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.common.calendar.DateRange;
import com.reservas.api.common.web.IdempotencyKey;
import com.reservas.api.common.web.PublicApi;
import com.reservas.api.common.web.dto.CalendarDayResponse;
import com.reservas.api.core.offering.web.RequiresOffering;
import com.reservas.api.transfers.exclusive.service.ExclusiveTripService;
import com.reservas.api.transfers.exclusive.web.dto.AvailableDayResponse;
import com.reservas.api.transfers.exclusive.web.dto.CreateExclusiveTripRequest;
import com.reservas.api.transfers.exclusive.web.dto.TripRouteResponse;
import com.reservas.api.transfers.shared.TransferOfferings;
import com.reservas.api.transfers.shared.web.OnlineBookingRequests;
import com.reservas.api.transfers.shared.web.dto.CustomerBookingResponse;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

/** Customers book a trip of their own, without an account. */
@RestController
@RequestMapping(PublicApi.BASE)
public class PublicExclusiveTripController {

    private final ExclusiveTripService exclusiveTrips;
    private final OnlineBookingRequests onlineBookings;

    public PublicExclusiveTripController(ExclusiveTripService exclusiveTrips, OnlineBookingRequests onlineBookings) {
        this.exclusiveTrips = exclusiveTrips;
        this.onlineBookings = onlineBookings;
    }

    /** Days that still take an exclusive trip (for the booking calendar). */
    @GetMapping("/exclusive-trips/available-days")
    @RequiresOffering(TransferOfferings.EXCLUSIVE)
    public List<AvailableDayResponse> availableDays(@RequestParam(required = false) LocalDate from,
                                                    @RequestParam(required = false) LocalDate to) {
        return exclusiveTrips.availableDays(from, to).stream().map(AvailableDayResponse::from).toList();
    }

    /** Month view of the exclusive trip page: free days (AVAILABLE) and days already taken (FULL). */
    @GetMapping("/exclusive-trips/calendar")
    @RequiresOffering(TransferOfferings.EXCLUSIVE)
    public List<CalendarDayResponse> exclusiveTripCalendar(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return exclusiveTrips.calendar(new DateRange(from, to)).stream().map(CalendarDayResponse::from).toList();
    }

    /** Routes to choose from. Empty if the company offers none: then the addresses are enough. */
    @GetMapping("/exclusive-trips/routes")
    @RequiresOffering(TransferOfferings.EXCLUSIVE)
    public List<TripRouteResponse> routes() {
        return exclusiveTrips.routes().stream().map(TripRouteResponse::from).toList();
    }

    @PostMapping("/exclusive-trips")
    @RequiresOffering(TransferOfferings.EXCLUSIVE)
    @ResponseStatus(HttpStatus.CREATED)
    public CustomerBookingResponse requestExclusiveTrip(
            @Valid @RequestBody CreateExclusiveTripRequest request,
            @RequestHeader(name = IdempotencyKey.HEADER, required = false) UUID requestId, HttpServletRequest http,
            HttpServletResponse response) {
        return onlineBookings.book(request.customer(), requestId, http, response,
                booking -> exclusiveTrips.book(booking, request.toDetails(), request.paymentMethod()));
    }
}
