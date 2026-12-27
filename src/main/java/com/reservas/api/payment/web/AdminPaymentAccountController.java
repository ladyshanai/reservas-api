package com.reservas.api.payment.web;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.common.web.CompanyAddress;
import com.reservas.api.payment.service.ConnectionAttempt;
import com.reservas.api.payment.service.PaymentAccountConnection;
import com.reservas.api.payment.service.PaymentAccountConnection.AccountView;
import com.reservas.api.payment.service.PaymentAccountConnection.StartedAttempt;
import com.reservas.api.payment.web.dto.AuthorizationRequest;
import com.reservas.api.payment.web.dto.AuthorizationResponse;
import com.reservas.api.payment.web.dto.PasswordRequest;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;

/** The account where the company collects online. Admin only: protected by the /api/v1/admin/** rule. */
@RestController
@RequestMapping("/api/v1/admin/company/payment-account")
public class AdminPaymentAccountController {

    private static final String ATTEMPT = AdminPaymentAccountController.class.getName() + ".attempt";

    private final PaymentAccountConnection connection;
    private final CompanyAddress addresses;

    public AdminPaymentAccountController(PaymentAccountConnection connection, CompanyAddress addresses) {
        this.connection = connection;
        this.addresses = addresses;
    }

    @GetMapping
    public AccountView current() {
        return connection.current();
    }

    /** "Conectar Mercado Pago": where to go to accept. A new attempt replaces the one before. */
    @PostMapping("/authorizations")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthorizationResponse start(@Valid @RequestBody PasswordRequest request,
                                       @AuthenticationPrincipal AuthenticatedUser admin, HttpServletRequest http) {
        StartedAttempt started = connection.start(addresses.slugOf(http).orElse(""), request.currentPassword(),
                admin.userId());
        http.getSession().setAttribute(ATTEMPT, started.attempt());
        return new AuthorizationResponse(started.url());
    }

    /** Back from the provider. */
    @PutMapping
    public AccountView finish(@Valid @RequestBody AuthorizationRequest request,
                              @AuthenticationPrincipal AuthenticatedUser admin, HttpSession session) {
        ConnectionAttempt attempt = (ConnectionAttempt) session.getAttribute(ATTEMPT);
        session.removeAttribute(ATTEMPT);
        return connection.finish(attempt, request.state(), request.code(), admin.userId());
    }

    /** A POST and not a DELETE, because it carries the password. */
    @PostMapping("/disconnections")
    public AccountView disconnect(@Valid @RequestBody PasswordRequest request,
                                  @AuthenticationPrincipal AuthenticatedUser admin) {
        return connection.disconnect(request.currentPassword(), admin.userId());
    }
}
