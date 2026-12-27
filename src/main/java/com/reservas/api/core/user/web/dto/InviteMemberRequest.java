package com.reservas.api.core.user.web.dto;

import com.reservas.api.common.phone.ValidPhone;
import com.reservas.api.core.user.domain.Role;
import com.reservas.api.core.user.service.TeamService.NewMember;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record InviteMemberRequest(
        @NotBlank(message = "El nombre es obligatorio")
        @Size(max = 120, message = "Usá hasta 120 caracteres") String name,
        @NotBlank(message = "El teléfono es obligatorio") @ValidPhone String phone,
        @NotNull(message = "Elegí un rol") Role role,
        @Size(max = 72, message = "La contraseña es muy larga") String currentPassword) {

    public NewMember toMember() {
        return new NewMember(name, phone, role);
    }

    /** Keeps the password out of logs. */
    @Override
    public String toString() {
        return "InviteMemberRequest[role=" + role + "]";
    }
}
