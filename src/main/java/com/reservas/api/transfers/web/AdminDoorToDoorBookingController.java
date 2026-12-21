package com.reservas.api.transfers.web;

import java.time.LocalDate;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.transfers.service.AdminDoorToDoorBookingService;
import com.reservas.api.transfers.web.dto.AdminDoorToDoorBookingResponse;

/** Admin only: protected by the /api/v1/admin/** rule in SecurityConfig. */
@RestController
public class AdminDoorToDoorBookingController {

    private final AdminDoorToDoorBookingService service;

    public AdminDoorToDoorBookingController(AdminDoorToDoorBookingService service) {
        this.service = service;
    }

    /** Without status, every booking of the day. A wrong date or status answers 400. */
    @GetMapping("/api/v1/admin/door-to-door-bookings")
    public List<AdminDoorToDoorBookingResponse> dayBookings(@RequestParam LocalDate date,
                                                            @RequestParam(required = false) BookingStatus status) {
        return service.dayBookings(date, status);
    }
}
