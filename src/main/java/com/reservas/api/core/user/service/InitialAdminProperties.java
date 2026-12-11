package com.reservas.api.core.user.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Initial administrator data, read from the environment (.env). Never in code. */
@ConfigurationProperties(prefix = "app.initial-admin")
public record InitialAdminProperties(String companySlug, String name, String phone, String password) {

    boolean isComplete() {
        return hasText(companySlug) && hasText(phone) && hasText(password);
    }

    String nameOrDefault() {
        return hasText(name) ? name : "Administrador";
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
