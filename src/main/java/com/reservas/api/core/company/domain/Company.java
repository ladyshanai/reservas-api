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

    /** File of the image of its home page. Null: it is shown without one. */
    @Column(name = "cover_key", length = 60)
    private String coverKey;

    /** First thing its home page says. Null: a general text. */
    @Column(length = 80)
    private String tagline;

    /** Its own conditions, below the ones the system knows. */
    @Column(length = 1000)
    private String terms;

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

    /** @param key null to take it out: the website manages without either of them */
    public void changeImage(CompanyImage kind, String key) {
        switch (kind) {
            case LOGO -> this.logoKey = key;
            case COVER -> this.coverKey = key;
        }
    }

    /** Null if it has none. */
    public String imageKey(CompanyImage kind) {
        return switch (kind) {
            case LOGO -> logoKey;
            case COVER -> coverKey;
        };
    }

    /** Texts of its home page; a blank one goes back to the general text. */
    public void changeHome(String tagline, String terms) {
        this.tagline = blankToNull(tagline);
        this.terms = blankToNull(terms);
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
    public String getTagline() { return tagline; }
    public String getTerms() { return terms; }
    public String getPrimaryColor() { return primaryColor; }
    public String getSecondaryColor() { return secondaryColor; }
    public String getWhatsapp() { return whatsapp; }
    public String getEmail() { return email; }
    public boolean isOnlinePaymentsAllowed() { return onlinePaymentsAllowed; }
    public boolean isActive() { return active; }
    public Instant getCreatedAt() { return createdAt; }
}
