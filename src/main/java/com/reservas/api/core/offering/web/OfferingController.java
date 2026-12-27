package com.reservas.api.core.offering.web;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.common.web.PublicApi;
import com.reservas.api.core.offering.domain.OfferingStatus;
import com.reservas.api.core.offering.repository.OfferingRepository;
import com.reservas.api.core.offering.web.dto.OfferingResponse;

@RestController
public class OfferingController {

    private final OfferingRepository offerings;

    public OfferingController(OfferingRepository offerings) {
        this.offerings = offerings;
    }

    /** Public: the services customers can book. The panel has its own list (AdminOfferingController). */
    @GetMapping(PublicApi.BASE + "/offerings")
    public List<OfferingResponse> list() {
        return offerings.findByStatusOrderByName(OfferingStatus.ENABLED).stream().map(OfferingResponse::from).toList();
    }
}
