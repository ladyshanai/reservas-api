package com.reservas.api.core.user.web;

import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.common.security.ActiveSessions;
import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.common.web.ClientIp;
import com.reservas.api.common.web.HostOnlyCookies;
import com.reservas.api.core.user.service.AuthenticationService;
import com.reservas.api.core.user.service.AuthenticationService.Login;
import com.reservas.api.core.user.service.AuthenticationService.Origin;
import com.reservas.api.core.user.service.LoginDevices;
import com.reservas.api.core.user.web.dto.LoginRequest;
import com.reservas.api.core.user.web.dto.UserResponse;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

/**
 * Session resource. POST creates a session (login).
 * DELETE /api/v1/sessions/current (logout) is handled by Spring Security.
 */
@RestController
@RequestMapping("/api/v1/sessions")
public class SessionController {

    /** Browser that already logged in. It opens nothing by itself (see LoginDevices). */
    private static final String DEVICE_COOKIE = "login_device";

    private final AuthenticationService authentication;
    private final SecurityContextRepository contextRepository;
    private final CsrfTokenRepository csrfRepository;
    private final ActiveSessions activeSessions;
    private final HostOnlyCookies cookies;

    public SessionController(AuthenticationService authentication, SecurityContextRepository contextRepository,
                             CsrfTokenRepository csrfRepository, ActiveSessions activeSessions,
                             HostOnlyCookies cookies) {
        this.authentication = authentication;
        this.contextRepository = contextRepository;
        this.csrfRepository = csrfRepository;
        this.activeSessions = activeSessions;
        this.cookies = cookies;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse create(@Valid @RequestBody LoginRequest login,
                               HttpServletRequest request, HttpServletResponse response) {
        Login accepted = authentication.authenticate(login.companySlug(), login.phone(), login.password(),
                new Origin(ClientIp.networkOf(request), cookies.read(request, DEVICE_COOKIE)));
        AuthenticatedUser user = accepted.user();
        cookies.write(response, DEVICE_COOKIE, accepted.deviceMark(), LoginDevices.LIFE);

        // New session id: nobody can reuse a previous session.
        request.getSession(true);
        request.changeSessionId();

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user, null, user.authorities()));
        SecurityContextHolder.setContext(context);
        contextRepository.saveContext(context, request, response);
        activeSessions.opened(request.getSession().getId(), user);

        // The previous CSRF token is no longer valid; the frontend requests a new one.
        csrfRepository.saveToken(null, request, response);
        return UserResponse.from(user);
    }
}
