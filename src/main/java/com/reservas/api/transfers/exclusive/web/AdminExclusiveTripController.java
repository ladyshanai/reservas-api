package com.reservas.api.transfers.exclusive.web;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.core.offering.web.RequiresOffering;
import com.reservas.api.transfers.exclusive.service.AdminExclusiveTripResponses;
import com.reservas.api.transfers.exclusive.service.AdminExclusiveTripService;
import com.reservas.api.transfers.exclusive.web.dto.AdminExclusiveTripResponse;
import com.reservas.api.transfers.shared.TransferOfferings;
import com.reservas.api.transfers.shared.web.dto.UpdateStatusRequest;

import jakarta.validation.Valid;

/** Admin only: protected by the /api/v1/admin/** rule in SecurityConfig. */
@RestController
@RequiresOffering(TransferOfferings.EXCLUSIVE)
@RequestMapping("/api/v1/admin/exclusive-trips")
public class AdminExclusiveTripController {

    private final AdminExclusiveTripService tripService;
    private final AdminExclusiveTripResponses responses;

    public AdminExclusiveTripController(AdminExclusiveTripService tripService, AdminExclusiveTripResponses responses) {
        this.tripService = tripService;
        this.responses = responses;
    }

    @GetMapping
    public List<AdminExclusiveTripResponse> list(@RequestParam(required = false) BookingStatus status) {
        return responses.of(tripService.list(status));
    }

    @GetMapping("/{tripId}")
    public AdminExclusiveTripResponse get(@PathVariable Long tripId) {
        return responses.of(tripService.get(tripId));
    }

    @PatchMapping("/{tripId}")
    public AdminExclusiveTripResponse changeStatus(@PathVariable Long tripId,
                                                   @Valid @RequestBody UpdateStatusRequest request) {
        return responses.of(tripService.changeStatus(tripId, request.status()));
    }
}
