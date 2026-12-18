package com.reservas.api.core.offering.web;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.common.web.PublicApi;
import com.reservas.api.core.offering.repository.OfferingRepository;
import com.reservas.api.core.offering.web.dto.OfferingResponse;

@RestController
public class OfferingController {

    private final OfferingRepository offerings;

    public OfferingController(OfferingRepository offerings) {
        this.offerings = offerings;
    }

    /** Public: customers pick a service; the admin panel uses the same list. */
    @GetMapping(PublicApi.BASE + "/offerings")
    public List<OfferingResponse> list() {
        return offerings.findByActiveTrueOrderByName().stream().map(OfferingResponse::from).toList();
    }
}
