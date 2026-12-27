package com.reservas.api.core.offering.web;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.core.offering.domain.Offering.OfferingBookingRules;
import com.reservas.api.core.offering.service.OfferingBookingRulesService;
import com.reservas.api.core.offering.service.OfferingDeparturesService;
import com.reservas.api.core.offering.service.OfferingDescriptionService;
import com.reservas.api.core.offering.service.OfferingStatusService;
import com.reservas.api.core.offering.web.dto.ManagedOfferingResponse;
import com.reservas.api.core.offering.web.dto.OfferingBookingRulesRequest;
import com.reservas.api.core.offering.web.dto.OfferingDeparturesRequest;
import com.reservas.api.core.offering.web.dto.OfferingDescriptionRequest;
import com.reservas.api.core.offering.web.dto.UpdateOfferingStatusRequest;

import jakarta.validation.Valid;

/** Admin only: protected by the /api/v1/admin/** rule in SecurityConfig. */
@RestController
@RequestMapping("/api/v1/admin/offerings")
public class AdminOfferingController {

    private final OfferingStatusService offerings;
    private final OfferingBookingRulesService rules;
    private final OfferingDeparturesService departures;
    private final OfferingDescriptionService descriptions;

    public AdminOfferingController(OfferingStatusService offerings, OfferingBookingRulesService rules,
                                   OfferingDeparturesService departures,
                                   OfferingDescriptionService descriptions) {
        this.offerings = offerings;
        this.rules = rules;
        this.departures = departures;
        this.descriptions = descriptions;
    }

    /** The services of the company, disabled ones included. The panel draws its sections from here. */
    @GetMapping
    public List<ManagedOfferingResponse> list() {
        return offerings.list().stream().map(ManagedOfferingResponse::from).toList();
    }

    @PatchMapping("/{offeringId}")
    public ManagedOfferingResponse changeStatus(@PathVariable Long offeringId,
                                                @Valid @RequestBody UpdateOfferingStatusRequest request,
                                                @AuthenticationPrincipal AuthenticatedUser admin) {
        return ManagedOfferingResponse.from(offerings.changeStatus(offeringId, request.status(), admin.userId()));
    }

    @PutMapping("/{offeringId}/departures")
    public ManagedOfferingResponse changeDepartures(@PathVariable Long offeringId,
                                                    @Valid @RequestBody OfferingDeparturesRequest request,
                                                    @AuthenticationPrincipal AuthenticatedUser admin) {
        departures.change(offeringId, request.shared(), admin.userId());
        return ManagedOfferingResponse.from(offerings.get(offeringId));
    }

    @PutMapping("/{offeringId}/description")
    public ManagedOfferingResponse changeDescription(@PathVariable Long offeringId,
                                                     @Valid @RequestBody OfferingDescriptionRequest request,
                                                     @AuthenticationPrincipal AuthenticatedUser admin) {
        descriptions.change(offeringId, request.description(), admin.userId());
        return ManagedOfferingResponse.from(offerings.get(offeringId));
    }

    @PutMapping("/{offeringId}/booking-rules")
    public OfferingBookingRules changeBookingRules(@PathVariable Long offeringId,
                                                   @Valid @RequestBody OfferingBookingRulesRequest request,
                                                   @AuthenticationPrincipal AuthenticatedUser admin) {
        return rules.update(offeringId, request.toRules(), admin.userId());
    }
}
