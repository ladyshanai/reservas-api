package com.reservas.api.core.rate.web;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.common.web.PublicApi;
import com.reservas.api.core.rate.service.RateService;
import com.reservas.api.core.rate.web.dto.OfferingRateResponse;

/** Customer view of the prices: current rate and the scheduled ones, so prices can be shown before booking. */
@RestController
public class RateController {

    private final RateService rateService;

    public RateController(RateService rateService) {
        this.rateService = rateService;
    }

    @GetMapping(PublicApi.BASE + "/offerings/{offeringId}/rates")
    public List<OfferingRateResponse> currentAndUpcoming(@PathVariable Long offeringId) {
        return rateService.currentAndUpcoming(offeringId).stream().map(OfferingRateResponse::from).toList();
    }
}
