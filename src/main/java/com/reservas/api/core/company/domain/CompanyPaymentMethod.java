package com.reservas.api.core.company.domain;

import java.time.Instant;
import java.util.Objects;

import com.reservas.api.common.persistence.TenantEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/** One way to pay as a company set it. The ones it never touched have no row (see {@link PaymentMethods}). */
@Entity
@Table(name = "company_payment_method")
public class CompanyPaymentMethod extends TenantEntity {

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    private PaymentMethod method;

    @Column(nullable = false)
    private boolean enabled;

    @Column(length = 300)
    private String instructions;

    @Column(name = "transfer_holder", length = 120)
    private String transferHolder;

    @Column(name = "transfer_alias", length = 20)
    private String transferAlias;

    @Column(name = "transfer_account", length = 22)
    private String transferAccount;

    @Column(name = "updated_by", nullable = false)
    private Long updatedBy;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected CompanyPaymentMethod() {
        // required by JPA
    }

    public CompanyPaymentMethod(PaymentMethod method) {
        this.method = Objects.requireNonNull(method, "method");
    }

    public void change(boolean enabled, PaymentDetails details, Long adminId, Instant now) {
        this.enabled = enabled;
        this.instructions = details.instructions();
        this.transferHolder = details.holder();
        this.transferAlias = details.alias();
        this.transferAccount = details.account();
        this.updatedBy = Objects.requireNonNull(adminId, "adminId");
        this.updatedAt = Objects.requireNonNull(now, "now");
    }

    public PaymentDetails details() {
        return new PaymentDetails(instructions, transferHolder, transferAlias, transferAccount);
    }

    public PaymentMethod getMethod() { return method; }
    public boolean isEnabled() { return enabled; }
    public Long getUpdatedBy() { return updatedBy; }
    public Instant getUpdatedAt() { return updatedAt; }
}
