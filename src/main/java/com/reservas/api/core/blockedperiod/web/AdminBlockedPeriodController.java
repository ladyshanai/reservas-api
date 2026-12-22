package com.reservas.api.core.blockedperiod.web;

import java.time.LocalDate;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.core.blockedperiod.service.BlockedPeriodService;
import com.reservas.api.core.blockedperiod.web.dto.BlockedPeriodResponse;
import com.reservas.api.core.blockedperiod.web.dto.CreateBlockedPeriodRequest;
import com.reservas.api.core.booking.web.dto.AffectedBookingResponse;

import jakarta.validation.Valid;

/** Admin only: protected by the /api/v1/admin/** rule in SecurityConfig. */
@RestController
@RequestMapping("/api/v1/admin/blocked-periods")
public class AdminBlockedPeriodController {

    private final BlockedPeriodService blockedPeriodService;

    public AdminBlockedPeriodController(BlockedPeriodService blockedPeriodService) {
        this.blockedPeriodService = blockedPeriodService;
    }

    @GetMapping
    public List<BlockedPeriodResponse> listCurrent() {
        return blockedPeriodService.listCurrent().stream().map(BlockedPeriodResponse::from).toList();
    }

    /** Bookings that must be cancelled before blocking those days. Without offeringId, the whole company. */
    @GetMapping("/affected-bookings")
    public List<AffectedBookingResponse> affectedBookings(@RequestParam LocalDate startDate,
                                                          @RequestParam LocalDate endDate,
                                                          @RequestParam(required = false) Long offeringId) {
        return blockedPeriodService.affectedBookings(offeringId, startDate, endDate).stream()
                .map(AffectedBookingResponse::from).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BlockedPeriodResponse create(@Valid @RequestBody CreateBlockedPeriodRequest request) {
        return BlockedPeriodResponse.from(blockedPeriodService.create(request.offeringId(), request.startDate(),
                request.endDate(), request.reason()));
    }

    @DeleteMapping("/{periodId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long periodId) {
        blockedPeriodService.delete(periodId);
    }
}
