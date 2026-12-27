package com.reservas.api.core.user.repository;

import com.reservas.api.core.user.domain.Role;

/** An active user of an active company. */
public record ActiveAccount(String name, Role role, String companySlug) {
}
