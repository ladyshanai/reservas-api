package com.reservas.api.transfers.web;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.common.calendar.DateRange;
import com.reservas.api.common.phone.PhoneFormat;
import com.reservas.api.common.web.IdempotencyKey;
import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.core.booking.domain.Customer;
import com.reservas.api.transfers.service.AdminDoorToDoorBookingService;
import com.reservas.api.transfers.service.BookingRetries;
import com.reservas.api.transfers.service.DoorToDoorBookingService;
import com.reservas.api.transfers.web.dto.AdminDoorToDoorBookingResponse;
import com.reservas.api.transfers.web.dto.BookedDayResponse;
import com.reservas.api.transfers.web.dto.CreateDoorToDoorBookingRequest;
import com.reservas.api.transfers.web.dto.CustomerBookingResponse;
import com.reservas.api.transfers.web.dto.UpdateStatusRequest;

import jakarta.validation.Valid;

/** Admin only: protected by the /api/v1/admin/** rule in SecurityConfig. */
@RestController
public class AdminDoorToDoorBookingController {

    private final AdminDoorToDoorBookingService service;
    private final DoorToDoorBookingService booking;
    private final BookingRetries retries;
    private final PhoneFormat phones;

    public AdminDoorToDoorBookingController(AdminDoorToDoorBookingService service, DoorToDoorBookingService booking,
                                            BookingRetries retries, PhoneFormat phones) {
        this.service = service;
        this.booking = booking;
        this.retries = retries;
        this.phones = phones;
    }

    /** "Nueva reserva": the company books for a customer. It waits for its payment, like one made on the web. */
    @PostMapping("/api/v1/admin/door-to-door-bookings")
    @ResponseStatus(HttpStatus.CREATED)
    public CustomerBookingResponse book(
            @Valid @RequestBody CreateDoorToDoorBookingRequest request,
            @RequestHeader(name = IdempotencyKey.HEADER, required = false) UUID requestId) {
        Customer customer = request.customer().toCustomer(phones);
        return CustomerBookingResponse.from(retries.bookOnce(requestId, customer, () ->
                booking.bookManually(customer, request.customer().channel(), requestId, request.toCommand())));
    }

    /** Cancels a booking (status CANCELLED) and frees its seats, while the departure has not left. */
    @PatchMapping("/api/v1/admin/door-to-door-bookings/{bookingId}")
    public AdminDoorToDoorBookingResponse changeStatus(@PathVariable Long bookingId,
                                                       @Valid @RequestBody UpdateStatusRequest request) {
        return service.changeStatus(bookingId, request.status());
    }

    /** Without status, every booking of the day. A wrong date or status answers 400. */
    @GetMapping("/api/v1/admin/door-to-door-bookings")
    public List<AdminDoorToDoorBookingResponse> dayBookings(@RequestParam LocalDate date,
                                                            @RequestParam(required = false) BookingStatus status) {
        return service.dayBookings(date, status);
    }

    /** Days with bookings, to mark them in the calendar of the panel. */
    @GetMapping("/api/v1/admin/door-to-door-bookings/days")
    public List<BookedDayResponse> bookedDays(@RequestParam LocalDate from, @RequestParam LocalDate to) {
        return service.bookedDays(new DateRange(from, to)).stream().map(BookedDayResponse::from).toList();
    }
}
