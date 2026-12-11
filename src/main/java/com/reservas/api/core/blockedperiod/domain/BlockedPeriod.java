package com.reservas.api.core.blockedperiod.domain;

import java.time.LocalDate;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.persistence.TenantEntity;
import com.reservas.api.core.offering.domain.Offering;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Single day or date range without service. With no offering, it blocks the whole company. */
@Entity
@Table(name = "blocked_period")
public class BlockedPeriod extends TenantEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "offering_id")
    private Offering offering;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Column(nullable = false, length = 200)
    private String reason;

    protected BlockedPeriod() {
        // required by JPA
    }

    /** offering null = the whole company. */
    public BlockedPeriod(Offering offering, LocalDate startDate, LocalDate endDate, String reason) {
        if (endDate.isBefore(startDate)) {
            throw new BusinessRuleException("La fecha de fin no puede ser anterior a la de inicio.");
        }
        this.offering = offering;
        this.startDate = startDate;
        this.endDate = endDate;
        this.reason = reason.trim();
    }

    /** True if this period blocks the given offering on the given date. */
    public boolean blocks(Long offeringId, LocalDate date) {
        boolean appliesToOffering = offering == null || offering.getId().equals(offeringId);
        return appliesToOffering && !date.isBefore(startDate) && !date.isAfter(endDate);
    }

    public Offering getOffering() { return offering; }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }
    public String getReason() { return reason; }
}
