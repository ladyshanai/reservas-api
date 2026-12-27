package com.reservas.api.core.company.domain;

import java.time.Instant;
import java.util.Objects;

import org.hibernate.annotations.DynamicUpdate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A company using the system (tenant root). It does not extend TenantEntity:
 * it is looked up by slug before knowing who the user is.
 * An update writes only what changed, so a company editing its brand never undoes what the platform just decided.
 */
@Entity
@DynamicUpdate
@Table(name = "company")
public class Company {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 60, updatable = false)
    private String slug;

    @Column(nullable = false, length = 120)
    private String name;

    /** File of its logo (see FileStorage). Null while it has none: the website shows its initials. */
    @Column(name = "logo_key", length = 60)
    private String logoKey;

    @Column(name = "primary_color", length = 7)
    private String primaryColor;

    @Column(name = "secondary_color", length = 7)
    private String secondaryColor;

    /** Shown to customers on the website. Null when the company does not publish it. */
    @Column(length = 30)
    private String whatsapp;

    @Column(length = 254)
    private String email;

    /** The platform decides it, not the company: a brake on who collects online. */
    @Column(name = "online_payments_allowed", nullable = false, insertable = false)
    private boolean onlinePaymentsAllowed;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false, insertable = false)
    private Instant createdAt;

    protected Company() {
        // required by JPA
    }

    public Company(String slug, String name) {
        this.slug = Objects.requireNonNull(slug, "slug");
        this.name = Objects.requireNonNull(name, "name");
    }

    public void changeBrand(String name, BrandColors colors) {
        this.name = name.strip();
        this.primaryColor = colors.primary();
        this.secondaryColor = colors.secondary();
    }

    /** @param logoKey null to go back to the initials */
    public void changeLogo(String logoKey) {
        this.logoKey = logoKey;
    }

    /** Public contact data; a blank value stops showing it. */
    public void changeContact(String whatsapp, String email) {
        this.whatsapp = blankToNull(whatsapp);
        this.email = blankToNull(email);
    }

    /** Only whoever runs the platform. It also needs an account where to collect. */
    public void setOnlinePaymentsAllowed(boolean allowed) {
        this.onlinePaymentsAllowed = allowed;
    }

    /** Its website and its panel stop answering, but nothing is deleted. */
    public void setActive(boolean active) {
        this.active = active;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    public Long getId() { return id; }
    public String getSlug() { return slug; }
    public String getName() { return name; }
    public String getLogoKey() { return logoKey; }
    public String getPrimaryColor() { return primaryColor; }
    public String getSecondaryColor() { return secondaryColor; }
    public String getWhatsapp() { return whatsapp; }
    public String getEmail() { return email; }
    public boolean isOnlinePaymentsAllowed() { return onlinePaymentsAllowed; }
    public boolean isActive() { return active; }
    public Instant getCreatedAt() { return createdAt; }
}
