package com.reservas.api.common.security;

import java.util.Optional;

/** What the owner of a session may do now. Asked on every request, so a deactivation or a new role is immediate. */
@FunctionalInterface
public interface AccountStatus {

    /** Empty if the user or their company was deactivated, or no longer exists. */
    Optional<Account> current(AuthenticatedUser user);

    /** @param user with the name and the role of this moment, which may not be the ones of the login */
    record Account(AuthenticatedUser user, String companySlug) {
    }
}
