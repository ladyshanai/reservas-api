package com.reservas.api.core.user.web.dto;

import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.core.user.domain.User;

public record UserResponse(Long id, String name, String role) {

    public static UserResponse from(AuthenticatedUser user) {
        return new UserResponse(user.userId(), user.name(), user.role());
    }

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getName(), user.getRole().name());
    }
}
