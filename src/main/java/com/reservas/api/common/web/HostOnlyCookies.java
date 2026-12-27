package com.reservas.api.common.web;

import java.net.URI;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.web.util.WebUtils;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Private cookies: scripts cannot read them, they only travel over https (or localhost) and other sites cannot send
 * them with their requests.
 */
@Component
public class HostOnlyCookies {

    /** Browsers only take it from the very host that sets it: not from a subdomain, nor over http. */
    private static final String PREFIX = "__Host-";

    private final String prefix;

    public HostOnlyCookies(@Value("${app.public-url}") URI publicUrl) {
        // Browsers refuse the prefix on http://localhost.
        this.prefix = "https".equals(publicUrl.getScheme()) ? PREFIX : "";
    }

    public String nameOf(String name) {
        return prefix + name;
    }

    public @Nullable String read(HttpServletRequest request, String name) {
        Cookie cookie = WebUtils.getCookie(request, nameOf(name));
        return cookie == null || cookie.getValue().isBlank() ? null : cookie.getValue();
    }

    public void write(HttpServletResponse response, String name, String value, Duration maxAge) {
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(nameOf(name), value)
                .httpOnly(true).secure(true).sameSite("Lax").path("/").maxAge(maxAge).build().toString());
    }
}
