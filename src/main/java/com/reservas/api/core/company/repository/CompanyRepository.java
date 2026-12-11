package com.reservas.api.core.company.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.core.company.domain.Company;

public interface CompanyRepository extends JpaRepository<Company, Long> {

    Optional<Company> findBySlugAndActiveTrue(String slug);

    List<Company> findByActiveTrue();

    default Company getActiveBySlug(String slug) {
        return findBySlugAndActiveTrue(slug)
                .orElseThrow(() -> new NotFoundException("La empresa indicada no existe o no está activa."));
    }
}
