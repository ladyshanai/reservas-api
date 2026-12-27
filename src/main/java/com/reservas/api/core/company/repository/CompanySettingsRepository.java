package com.reservas.api.core.company.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.reservas.api.core.company.domain.CompanySettings;

public interface CompanySettingsRepository extends JpaRepository<CompanySettings, Long> {

    /** The one of the current company: there is one per company. */
    Optional<CompanySettings> findFirstBy();
}
