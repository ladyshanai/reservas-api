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
import com.reservas.api.transfers.service.AdminParcelService;
import com.reservas.api.transfers.web.dto.AdminParcelResponse;
import com.reservas.api.transfers.web.dto.QuoteParcelRequest;
import com.reservas.api.transfers.web.dto.UpdateStatusRequest;

import jakarta.validation.Valid;

/** Admin only: protected by the /api/v1/admin/** rule in SecurityConfig. */
@RestController
@RequestMapping("/api/v1/admin/parcels")
public class AdminParcelController {

    private final AdminParcelService parcelService;

    public AdminParcelController(AdminParcelService parcelService) {
        this.parcelService = parcelService;
    }

    @GetMapping
    public List<AdminParcelResponse> list(@RequestParam(required = false) BookingStatus status) {
        return parcelService.list(status).stream().map(AdminParcelResponse::from).toList();
    }

    @GetMapping("/{parcelId}")
    public AdminParcelResponse get(@PathVariable Long parcelId) {
        return AdminParcelResponse.from(parcelService.get(parcelId));
    }

    @PutMapping("/{parcelId}/quote")
    public AdminParcelResponse quote(@PathVariable Long parcelId, @Valid @RequestBody QuoteParcelRequest request) {
        return AdminParcelResponse.from(parcelService.quote(parcelId, request.price()));
    }

    @PatchMapping("/{parcelId}")
    public AdminParcelResponse changeStatus(@PathVariable Long parcelId,
                                            @Valid @RequestBody UpdateStatusRequest request) {
        return AdminParcelResponse.from(parcelService.changeStatus(parcelId, request.status()));
    }
}
