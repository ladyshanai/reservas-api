package com.reservas.api.transfers.web;

import java.time.LocalDate;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.transfers.service.ExclusiveTripService;
import com.reservas.api.transfers.web.dto.AvailableDayResponse;
import com.reservas.api.transfers.web.dto.CreateExclusiveTripRequest;
import com.reservas.api.transfers.web.dto.ExclusiveTripResponse;
import com.reservas.api.transfers.web.dto.UpdateStatusRequest;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/exclusive-trips")
public class ExclusiveTripController {

    private final ExclusiveTripService tripService;

    public ExclusiveTripController(ExclusiveTripService tripService) {
        this.tripService = tripService;
    }

    /** Days that still take an exclusive trip (for the booking calendar). */
    @GetMapping("/available-days")
    public List<AvailableDayResponse> availableDays(@RequestParam(required = false) LocalDate from,
                                                    @RequestParam(required = false) LocalDate to) {
        return tripService.availableDays(from, to).stream().map(AvailableDayResponse::from).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ExclusiveTripResponse create(@Valid @RequestBody CreateExclusiveTripRequest request,
                                        @AuthenticationPrincipal AuthenticatedUser user) {
        return ExclusiveTripResponse.from(tripService.request(user.userId(), request.toDetails()));
    }

    @GetMapping
    public List<ExclusiveTripResponse> listOwn(@AuthenticationPrincipal AuthenticatedUser user) {
        return tripService.listOwn(user.userId()).stream().map(ExclusiveTripResponse::from).toList();
    }

    @GetMapping("/{tripId}")
    public ExclusiveTripResponse getOwn(@PathVariable Long tripId, @AuthenticationPrincipal AuthenticatedUser user) {
        return ExclusiveTripResponse.from(tripService.getOwn(tripId, user.userId()));
    }

    @PatchMapping("/{tripId}")
    public ExclusiveTripResponse changeStatus(@PathVariable Long tripId,
                                              @Valid @RequestBody UpdateStatusRequest request,
                                              @AuthenticationPrincipal AuthenticatedUser user) {
        return ExclusiveTripResponse.from(tripService.changeStatus(tripId, user.userId(), request.status()));
    }
}
