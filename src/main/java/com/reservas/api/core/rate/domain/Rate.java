package com.reservas.api.core.rate.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.persistence.TenantEntity;
import com.reservas.api.core.offering.domain.Offering;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Price of an offering from a date on. A price change is a new row, never an edit. */
@Entity
@Table(name = "rate")
public class Rate extends TenantEntity {

    private static final String DEFAULT_CURRENCY = "ARS";

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "offering_id", nullable = false, updatable = false)
    private Offering offering;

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
        if (amount == null || amount.signum() < 0) {
            throw new BusinessRuleException("El precio no puede ser negativo.");
        }
        this.offering = Objects.requireNonNull(offering, "offering");
        this.amount = amount;
        this.currency = DEFAULT_CURRENCY;
        this.validFrom = Objects.requireNonNull(validFrom, "validFrom");
    }

    public Offering getOffering() { return offering; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public LocalDate getValidFrom() { return validFrom; }
}
