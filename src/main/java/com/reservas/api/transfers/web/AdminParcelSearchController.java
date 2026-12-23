package com.reservas.api.transfers.web;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.transfers.service.AdminParcelSearchService;
import com.reservas.api.transfers.web.dto.ParcelPageResponse;
import com.reservas.api.transfers.web.dto.ParcelSearchRequest;

import jakarta.validation.Valid;

/** Admin only: protected by the /api/v1/admin/** rule in SecurityConfig. */
@RestController
public class AdminParcelSearchController {

    private final AdminParcelSearchService service;

    public AdminParcelSearchController(AdminParcelSearchService service) {
        this.service = service;
    }

    @PostMapping("/api/v1/admin/parcel-searches")
    public ParcelPageResponse search(@Valid @RequestBody ParcelSearchRequest request) {
        return ParcelPageResponse.from(
                service.search(request.toSearch(), request.status(), request.page(), request.size()));
    }
}
