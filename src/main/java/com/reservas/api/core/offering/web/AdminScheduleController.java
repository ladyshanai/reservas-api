package com.reservas.api.core.offering.web;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.core.booking.web.dto.AffectedBookingResponse;
import com.reservas.api.core.offering.service.ScheduleAdminService;
import com.reservas.api.core.offering.web.dto.CreateScheduleRequest;
import com.reservas.api.core.offering.web.dto.ScheduleChangeResponse;
import com.reservas.api.core.offering.web.dto.ScheduleResponse;
import com.reservas.api.core.offering.web.dto.UpdateScheduleRequest;
import com.reservas.api.core.offering.web.dto.UpdateScheduleStatusRequest;

import jakarta.validation.Valid;

/** Admin only: protected by the /api/v1/admin/** rule in SecurityConfig. */
@RestController
public class AdminScheduleController {

    private final ScheduleAdminService scheduleService;

    public AdminScheduleController(ScheduleAdminService scheduleService) {
        this.scheduleService = scheduleService;
    }

    @GetMapping("/api/v1/admin/offerings/{offeringId}/schedules")
    public List<ScheduleResponse> list(@PathVariable Long offeringId) {
        return scheduleService.list(offeringId).stream().map(ScheduleResponse::from).toList();
    }

    @PostMapping("/api/v1/admin/offerings/{offeringId}/schedules")
    @ResponseStatus(HttpStatus.CREATED)
    public ScheduleResponse create(@PathVariable Long offeringId, @Valid @RequestBody CreateScheduleRequest request) {
        return ScheduleResponse.from(scheduleService.create(offeringId, request.day(), request.departureTime(),
                request.routeId(), request.capacity()));
    }

    /** Customers that moving or deactivating the rule would touch. Changes nothing. */
    @GetMapping("/api/v1/admin/schedules/{scheduleId}/affected-bookings")
    public List<AffectedBookingResponse> affectedBookings(@PathVariable Long scheduleId) {
        return scheduleService.affectedBookings(scheduleId).stream().map(AffectedBookingResponse::from).toList();
    }

    @PutMapping("/api/v1/admin/schedules/{scheduleId}")
    public ScheduleChangeResponse update(@PathVariable Long scheduleId,
                                         @Valid @RequestBody UpdateScheduleRequest request) {
        return ScheduleChangeResponse.from(scheduleService.update(scheduleId, request.departureTime(),
                request.routeId(), request.capacity()));
    }

    @PatchMapping("/api/v1/admin/schedules/{scheduleId}")
    public ScheduleChangeResponse setActive(@PathVariable Long scheduleId,
                                            @Valid @RequestBody UpdateScheduleStatusRequest request) {
        return ScheduleChangeResponse.from(scheduleService.setActive(scheduleId, request.active()));
    }
}
