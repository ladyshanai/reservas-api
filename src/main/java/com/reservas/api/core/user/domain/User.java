package com.reservas.api.core.user.domain;

import java.time.Instant;
import java.util.Objects;

import com.reservas.api.common.domain.PhoneNumber;
import com.reservas.api.common.persistence.TenantEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/** Administrator of a company (customers book without an account). Only the password hash is stored. */
@Entity
@Table(name = "users")
public class User extends TenantEntity {

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false, length = 30)
    private String phone;

    @Column(length = 254)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    @Column(nullable = false)
    private boolean active = true;

    /** False while an invited person has not chosen it: they cannot log in yet. */
    @Column(name = "password_set", nullable = false)
    private boolean passwordSet = true;

    @Column(name = "created_at", nullable = false, updatable = false, insertable = false)
    private Instant createdAt;

    protected User() {
        // required by JPA
    }

    public User(String name, String phone, String email, String passwordHash, Role role) {
        this.name = Objects.requireNonNull(name, "name");
        this.phone = PhoneNumber.normalize(phone);
        this.email = email;
        this.passwordHash = Objects.requireNonNull(passwordHash, "passwordHash");
        this.role = Objects.requireNonNull(role, "role");
    }

    /** Someone who still has to choose their password. unusableHash: of a random one that nobody knows. */
    public static User invited(String name, String phone, Role role, String unusableHash) {
        User user = new User(name, phone, null, unusableHash, role);
        user.passwordSet = false;
        return user;
    }

    public void changePassword(String newPasswordHash) {
        this.passwordHash = Objects.requireNonNull(newPasswordHash, "newPasswordHash");
        this.passwordSet = true;
    }

    public void changeRole(Role newRole) {
        this.role = Objects.requireNonNull(newRole, "newRole");
    }

    /** Accounts are never deleted: they tell who recorded each payment. */
    public void setActive(boolean active) {
        this.active = active;
    }

    public boolean canLogIn() {
        return active && passwordSet;
    }

    public String getName() { return name; }
    public String getPhone() { return phone; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public Role getRole() { return role; }
    public boolean isPasswordSet() { return passwordSet; }
    public boolean isActive() { return active; }
    public Instant getCreatedAt() { return createdAt; }
}
