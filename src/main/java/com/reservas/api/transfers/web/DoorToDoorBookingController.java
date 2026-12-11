package com.reservas.api.transfers.web;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.core.booking.web.dto.BookingResponse;
import com.reservas.api.transfers.service.DoorToDoorBookingService;
import com.reservas.api.transfers.web.dto.CreateDoorToDoorBookingRequest;

import jakarta.validation.Valid;

@RestController
public class DoorToDoorBookingController {

    private final DoorToDoorBookingService bookingService;

    public DoorToDoorBookingController(DoorToDoorBookingService bookingService) {
        this.bookingService = bookingService;
    }

    @PostMapping("/api/v1/bookings")
    @ResponseStatus(HttpStatus.CREATED)
    public BookingResponse create(@Valid @RequestBody CreateDoorToDoorBookingRequest request,
                                  @AuthenticationPrincipal AuthenticatedUser user) {
        return BookingResponse.from(bookingService.book(user.userId(), request.toCommand()));
    }
}
