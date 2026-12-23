package com.reservas.api.core.user.web;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.common.security.ActiveSessions;
import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.core.user.service.PasswordService;
import com.reservas.api.core.user.web.dto.ChangePasswordRequest;
import com.reservas.api.core.user.web.dto.UserResponse;

import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;

/** Current user (admin). Customers have no account: they book through the public API. */
@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final PasswordService passwords;
    private final ActiveSessions activeSessions;

    public UserController(PasswordService passwords, ActiveSessions activeSessions) {
        this.passwords = passwords;
        this.activeSessions = activeSessions;
    }

    @GetMapping("/me")
    public UserResponse me(@AuthenticationPrincipal AuthenticatedUser user) {
        return UserResponse.from(user);
    }

    /** Changes the password and closes the sessions open on other devices. This one goes on. */
    @PutMapping("/me/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@AuthenticationPrincipal AuthenticatedUser user,
                               @Valid @RequestBody ChangePasswordRequest request, HttpSession session) {
        passwords.change(user.userId(), request.currentPassword(), request.newPassword());
        activeSessions.closeOthers(session.getId(), user);
    }
}
