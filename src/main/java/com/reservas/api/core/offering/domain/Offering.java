package com.reservas.api.core.offering.domain;

import java.util.Objects;

import com.reservas.api.common.persistence.TenantEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** A service offered by a company (e.g. door to door, parcel, exclusive trip). */
@Entity
@Table(name = "offering")
public class Offering extends TenantEntity {

    @Column(nullable = false, length = 40, updatable = false)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private BusinessModule module;

    @Enumerated(EnumType.STRING)
    @Column(name = "pricing_mode", nullable = false, length = 20)
    private PricingMode pricingMode;

    /** Offering whose slots this one shares, if any. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "base_offering_id")
    private Offering baseOffering;

    @Column(nullable = false)
    private boolean active = true;

    protected Offering() {
        // required by JPA
    }

    public Offering(String code, String name, BusinessModule module, PricingMode pricingMode) {
        this.code = Objects.requireNonNull(code, "code");
        this.name = Objects.requireNonNull(name, "name");
        this.module = Objects.requireNonNull(module, "module");
        this.pricingMode = Objects.requireNonNull(pricingMode, "pricingMode");
    }

    public String getCode() { return code; }
    public String getName() { return name; }
    public BusinessModule getModule() { return module; }
    public PricingMode getPricingMode() { return pricingMode; }
    public Offering getBaseOffering() { return baseOffering; }
    public boolean isActive() { return active; }
}
