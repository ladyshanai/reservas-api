package com.reservas.api.transfers.web;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.transfers.service.AdminExclusiveTripService;
import com.reservas.api.transfers.web.dto.AdminExclusiveTripResponse;
import com.reservas.api.transfers.web.dto.QuoteExclusiveTripRequest;
import com.reservas.api.transfers.web.dto.UpdateStatusRequest;

import jakarta.validation.Valid;

/** Admin only: protected by the /api/v1/admin/** rule in SecurityConfig. */
@RestController
@RequestMapping("/api/v1/admin/exclusive-trips")
public class AdminExclusiveTripController {

    private final AdminExclusiveTripService tripService;

    public AdminExclusiveTripController(AdminExclusiveTripService tripService) {
        this.tripService = tripService;
    }

    @GetMapping
    public List<AdminExclusiveTripResponse> list(@RequestParam(required = false) BookingStatus status) {
        return tripService.list(status).stream().map(AdminExclusiveTripResponse::from).toList();
    }

    @GetMapping("/{tripId}")
    public AdminExclusiveTripResponse get(@PathVariable Long tripId) {
        return AdminExclusiveTripResponse.from(tripService.get(tripId));
    }

    @PutMapping("/{tripId}/quote")
    public AdminExclusiveTripResponse quote(@PathVariable Long tripId,
                                            @Valid @RequestBody QuoteExclusiveTripRequest request) {
        return AdminExclusiveTripResponse.from(tripService.quote(tripId, request.price(), request.agreedTime()));
    }

    @PatchMapping("/{tripId}")
    public AdminExclusiveTripResponse changeStatus(@PathVariable Long tripId,
                                                   @Valid @RequestBody UpdateStatusRequest request) {
        return AdminExclusiveTripResponse.from(tripService.changeStatus(tripId, request.status()));
    }
}
