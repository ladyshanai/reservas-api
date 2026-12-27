package com.reservas.api.core.company.web;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.core.company.domain.CompanySettings.BookingRules;
import com.reservas.api.core.company.service.CompanyBookingRules;
import com.reservas.api.core.company.web.dto.BookingRulesRequest;

import jakarta.validation.Valid;

/** Admin only: protected by the /api/v1/admin/** rule in SecurityConfig. */
@RestController
@RequestMapping("/api/v1/admin/company/booking-rules")
public class AdminBookingRulesController {

    private final CompanyBookingRules rules;

    public AdminBookingRulesController(CompanyBookingRules rules) {
        this.rules = rules;
    }

    @GetMapping
    public BookingRules get() {
        return rules.current();
    }

    @PutMapping
    public BookingRules update(@Valid @RequestBody BookingRulesRequest request,
                               @AuthenticationPrincipal AuthenticatedUser admin) {
        return rules.update(request.toRules(), admin.userId());
    }
}
