package com.reservas.api.core.rate.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.persistence.TenantEntity;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.route.domain.Route;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Price of an offering (or of one of its options, the {@code variant}), for one route or for all of them, from a date on.
 * A price change is a new row, never an edit.
 */
@Entity
@Table(name = "rate")
public class Rate extends TenantEntity {

    /** Variant of offerings that have a single price. */
    public static final String STANDARD = "STANDARD";

    private static final String DEFAULT_CURRENCY = "ARS";

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "offering_id", nullable = false, updatable = false)
    private Offering offering;

    @Column(nullable = false, length = 20, updatable = false)
    private String variant;

    /** Null for every route without a price of its own. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "route_id", updatable = false)
    private Route route;

    @Column(nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal amount;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, length = 3, updatable = false)
    private String currency;

    @Column(name = "valid_from", nullable = false, updatable = false)
    private LocalDate validFrom;

    protected Rate() {
        // required by JPA
    }

    public Rate(Offering offering, BigDecimal amount, LocalDate validFrom) {
        this(offering, STANDARD, null, amount, validFrom);
    }

    public Rate(Offering offering, String variant, @Nullable Route route, BigDecimal amount, LocalDate validFrom) {
        if (amount == null || amount.signum() <= 0) {
            throw new BusinessRuleException("El precio debe ser mayor a cero.");
        }
        this.offering = Objects.requireNonNull(offering, "offering");
        this.variant = Objects.requireNonNull(variant, "variant");
        this.route = route;
        this.amount = amount;
        this.currency = DEFAULT_CURRENCY;
        this.validFrom = Objects.requireNonNull(validFrom, "validFrom");
    }

    public Offering getOffering() { return offering; }
    public String getVariant() { return variant; }
    public @Nullable Long getRouteId() { return route == null ? null : route.getId(); }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public LocalDate getValidFrom() { return validFrom; }
}
