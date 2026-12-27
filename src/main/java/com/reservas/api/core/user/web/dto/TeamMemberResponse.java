package com.reservas.api.core.user.web.dto;

import com.reservas.api.core.user.domain.Role;
import com.reservas.api.core.user.domain.User;

/** @param pending invited, and has not chosen a password yet */
public record TeamMemberResponse(Long id, String name, String phone, Role role, boolean active, boolean pending) {

    public static TeamMemberResponse from(User user) {
        return new TeamMemberResponse(user.getId(), user.getName(), user.getPhone(), user.getRole(), user.isActive(),
                !user.isPasswordSet());
    }
}
