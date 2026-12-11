package com.reservas.api.common.persistence;

import org.hibernate.annotations.TenantId;

import jakarta.persistence.Column;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;

/**
 * Base class of every entity that belongs to a company.
 * {@code @TenantId} makes Hibernate filter every query by the current company
 * and fill {@code company_id} on insert. Nobody writes it by hand.
 */
@MappedSuperclass
public abstract class TenantEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @TenantId
    @Column(name = "company_id", nullable = false, updatable = false)
    private Long companyId;

    public Long getId() {
        return id;
    }

    public Long getCompanyId() {
        return companyId;
    }
}
