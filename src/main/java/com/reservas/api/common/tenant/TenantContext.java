package com.reservas.api.common.tenant;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

import org.springframework.stereotype.Component;

/**
 * Holds the current company for the thread serving the request.
 * It must always be cleared afterwards (use {@link #runAs} or try/finally),
 * so a reused thread never carries the company of another request.
 */
@Component
public class TenantContext implements CurrentTenant {

    private static final ThreadLocal<Long> COMPANY = new ThreadLocal<>();

    @Override
    public Optional<Long> companyId() {
        return Optional.ofNullable(COMPANY.get());
    }

    public void set(Long companyId) {
        COMPANY.set(Objects.requireNonNull(companyId, "companyId"));
    }

    public void clear() {
        COMPANY.remove();
    }

    /** Runs the action as the given company and restores the previous context afterwards. */
    public <T> T runAs(Long companyId, Supplier<T> action) {
        Long previous = COMPANY.get();
        set(companyId);
        try {
            return action.get();
        } finally {
            if (previous == null) {
                clear();
            } else {
                COMPANY.set(previous);
            }
        }
    }
}
