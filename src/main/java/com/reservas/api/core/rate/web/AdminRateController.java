package com.reservas.api.core.rate.web;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.core.rate.service.RateService;
import com.reservas.api.core.rate.web.dto.CreateRateRequest;
import com.reservas.api.core.rate.web.dto.RateResponse;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/admin/offerings/{offeringId}/rates")
public class AdminRateController {

    private final RateService rateService;

    public AdminRateController(RateService rateService) {
        this.rateService = rateService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RateResponse create(@PathVariable Long offeringId, @Valid @RequestBody CreateRateRequest request) {
        return RateResponse.from(rateService.create(offeringId, request.variant(), request.routeId(), request.amount(),
                request.validFrom()));
    }

    @GetMapping
    public List<RateResponse> history(@PathVariable Long offeringId) {
        return rateService.history(offeringId).stream().map(RateResponse::from).toList();
    }
}
