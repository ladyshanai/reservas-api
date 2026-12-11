package com.reservas.api.core.booking.web;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.core.booking.service.BookingService;
import com.reservas.api.core.booking.web.dto.BookingResponse;
import com.reservas.api.core.booking.web.dto.UpdateBookingStatusRequest;

import jakarta.validation.Valid;

/** The logged-in customer's bookings. Creation lives in each module (e.g. transfers). */
@RestController
@RequestMapping("/api/v1/bookings")
public class BookingController {

    private final BookingService bookingService;

    public BookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @GetMapping
    public List<BookingResponse> listOwn(@AuthenticationPrincipal AuthenticatedUser user) {
        return bookingService.listOwn(user.userId()).stream().map(BookingResponse::from).toList();
    }

    @PatchMapping("/{bookingId}")
    public BookingResponse changeStatus(@PathVariable Long bookingId,
                                        @Valid @RequestBody UpdateBookingStatusRequest request,
                                        @AuthenticationPrincipal AuthenticatedUser user) {
        return BookingResponse.from(bookingService.changeStatus(bookingId, user.userId(), request.status()));
    }
}
