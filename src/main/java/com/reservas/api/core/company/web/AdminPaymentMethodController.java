package com.reservas.api.core.company.web;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.core.company.domain.PaymentMethod;
import com.reservas.api.core.company.service.PaymentMethodSettings;
import com.reservas.api.core.company.web.dto.PaymentMethodRequest;
import com.reservas.api.core.company.web.dto.PaymentMethodResponse;

import jakarta.validation.Valid;

/** Admin only: protected by the /api/v1/admin/** rule in SecurityConfig. */
@RestController
@RequestMapping("/api/v1/admin/company/payment-methods")
public class AdminPaymentMethodController {

    private final PaymentMethodSettings settings;

    public AdminPaymentMethodController(PaymentMethodSettings settings) {
        this.settings = settings;
    }

    @GetMapping
    public List<PaymentMethodResponse> all() {
        return settings.all().stream().map(PaymentMethodResponse::from).toList();
    }

    /** The whole method as it should be. currentPassword: only if what customers read changes. */
    @PutMapping("/{method}")
    public PaymentMethodResponse update(@PathVariable PaymentMethod method,
                                        @Valid @RequestBody PaymentMethodRequest request,
                                        @AuthenticationPrincipal AuthenticatedUser admin) {
        return PaymentMethodResponse.from(
                settings.update(request.toChange(method), request.currentPassword(), admin.userId()));
    }
}
