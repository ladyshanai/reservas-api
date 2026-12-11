package com.reservas.api.support;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.reservas.api.common.security.AuthenticatedUser;

/** Runs a MockMvc request as the given logged-in user. */
public final class AuthHelper {

    private AuthHelper() {
    }

    public static RequestPostProcessor as(AuthenticatedUser user) {
        return authentication(UsernamePasswordAuthenticationToken.authenticated(user, null, user.authorities()));
    }
}
