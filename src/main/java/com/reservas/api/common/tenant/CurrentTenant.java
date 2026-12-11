package com.reservas.api.common.tenant;

import java.util.Optional;

/**
 * Exposes the company (tenant) of the current request.
 * Code depends on this interface, not on how the company is obtained.
 */
public interface CurrentTenant {

    Optional<Long> companyId();
}
