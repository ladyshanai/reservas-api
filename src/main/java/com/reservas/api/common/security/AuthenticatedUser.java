package com.reservas.api.common.security;

import java.io.Serializable;
import java.util.List;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/** Minimal data of the logged-in user kept in the session. Never the password. */
public record AuthenticatedUser(Long userId, Long companyId, String name, String role) implements Serializable {

    public List<GrantedAuthority> authorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
