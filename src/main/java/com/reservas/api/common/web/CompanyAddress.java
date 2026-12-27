package com.reservas.api.common.web;

import java.net.URI;
import java.util.Locale;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Address of the website of each company: its slug right under the base domain ("empresa.dominio.com").
 * An address never gives permissions. It only tells which company a visitor expects.
 */
@Component
public class CompanyAddress {

    private static final String LOCALHOST = "localhost";

    private final String baseDomain;
    private final URI publicUrl;

    public CompanyAddress(@Value("${app.base-domain}") String baseDomain, @Value("${app.public-url}") URI publicUrl) {
        this.baseDomain = baseDomain.strip().toLowerCase(Locale.ROOT);
        this.publicUrl = publicUrl;
        requireSameDomain();
    }

    /** The links to every company would lead to another domain. */
    private void requireSameDomain() {
        String host = publicUrl.getHost();
        boolean isLocal = LOCALHOST.equals(baseDomain) && "127.0.0.1".equals(host);
        if (!isLocal && (baseDomain.isEmpty() || host == null
                || !(host.equals(baseDomain) || host.endsWith("." + baseDomain)))) {
            throw new IllegalStateException(
                    "APP_BASE_DOMAIN=%s no corresponde a APP_PUBLIC_URL=%s. Con https://empresa.dominio.com va dominio.com."
                            .formatted(baseDomain, publicUrl));
        }
    }

    /** The slug in the address of the request; empty if it is not the address of a company. */
    public Optional<String> slugOf(HttpServletRequest request) {
        String host = request.getServerName().toLowerCase(Locale.ROOT);
        String suffix = "." + baseDomain;
        if (!host.endsWith(suffix)) {
            return Optional.empty();
        }
        String label = host.substring(0, host.length() - suffix.length());
        return label.isEmpty() || label.contains(".") ? Optional.empty() : Optional.of(label);
    }

    /**
     * Website of a company as the visitor is using it: its own address, or the main one while they came through it.
     * Without a final slash. Whatever else the request says is ignored.
     */
    public String webOf(String slug, HttpServletRequest request) {
        return request.getServerName().equalsIgnoreCase(publicUrl.getHost()) ? mainWeb() : webOf(slug);
    }

    /** APP_PUBLIC_URL, without a final slash. */
    public String mainWeb() {
        return publicUrl.toString().replaceAll("/+$", "");
    }

    /** Website of a company, without a final slash. */
    public String webOf(String slug) {
        String port = publicUrl.getPort() < 0 ? "" : ":" + publicUrl.getPort();
        return publicUrl.getScheme() + "://" + slug + "." + baseDomain + port;
    }
}
