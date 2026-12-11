package com.reservas.api.core.user.web;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.core.user.service.RegistrationService;
import com.reservas.api.core.user.web.dto.RegisterUserRequest;
import com.reservas.api.core.user.web.dto.UserResponse;

import jakarta.validation.Valid;

/** User resource: customer sign-up and current user. */
@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final RegistrationService registration;

    public UserController(RegistrationService registration) {
        this.registration = registration;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse register(@Valid @RequestBody RegisterUserRequest request) {
        return UserResponse.from(registration.registerCustomer(request.companySlug(), request.name(),
                request.phone(), request.email(), request.password()));
    }

    @GetMapping("/me")
    public UserResponse me(@AuthenticationPrincipal AuthenticatedUser user) {
        return UserResponse.from(user);
    }
}
