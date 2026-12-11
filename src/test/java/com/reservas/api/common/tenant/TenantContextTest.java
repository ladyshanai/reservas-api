package com.reservas.api.common.tenant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Unit test of the tenant context: no database needed. */
class TenantContextTest {

    private final TenantContext context = new TenantContext();

    @AfterEach
    void clear() {
        context.clear();
    }

    @Test
    void hasNoCompanyByDefault() {
        assertThat(context.companyId()).isEmpty();
    }

    @Test
    void runAsUsesTheCompanyAndThenClearsIt() {
        Long inside = context.runAs(7L, () -> context.companyId().orElseThrow());

        assertThat(inside).isEqualTo(7L);
        assertThat(context.companyId()).isEmpty();
    }

    @Test
    void runAsRestoresThePreviousCompany() {
        context.set(1L);

        context.runAs(2L, () -> context.companyId().orElseThrow());

        assertThat(context.companyId()).contains(1L);
    }

    @Test
    void runAsClearsTheContextEvenOnError() {
        assertThatThrownBy(() -> context.runAs(3L, () -> {
            throw new IllegalStateException("fails on purpose");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(context.companyId()).isEmpty();
    }

    @Test
    void rejectsANullCompany() {
        assertThatThrownBy(() -> context.set(null)).isInstanceOf(NullPointerException.class);
    }
}
