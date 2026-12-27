package com.reservas.api.core.company.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.core.company.domain.Company;
import jakarta.persistence.LockModeType;

public interface CompanyRepository extends JpaRepository<Company, Long> {

    Optional<Company> findBySlug(String slug);

    Optional<Company> findBySlugAndActiveTrue(String slug);

    List<Company> findByActiveTrue();

    /** For changes of the company that must go one at a time. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Company c where c.id = :id")
    Optional<Company> findByIdForUpdate(Long id);

    default Company getActiveBySlug(String slug) {
        return findBySlugAndActiveTrue(slug)
                .orElseThrow(() -> new NotFoundException("La empresa indicada no existe o no está activa."));
    }
}
