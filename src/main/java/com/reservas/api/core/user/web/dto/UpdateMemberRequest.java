package com.reservas.api.core.user.web.dto;

import com.reservas.api.core.user.domain.Role;
import com.reservas.api.core.user.service.TeamService.MemberChange;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Size;

/** What is null stays as it is. */
public record UpdateMemberRequest(
        Role role,
        Boolean active,
        @Size(max = 72, message = "La contraseña es muy larga") String currentPassword) {

    @AssertTrue(message = "Indicá qué cambiar")
    boolean isChangingSomething() {
        return role != null || active != null;
    }

    public MemberChange toChange() {
        return new MemberChange(role, active);
    }

    /** Keeps the password out of logs. */
    @Override
    public String toString() {
        return "UpdateMemberRequest[role=" + role + ", active=" + active + "]";
    }
}
