package com.reservas.api.core.bookingaccess.web;

import java.time.Duration;
import java.util.Map;

import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerMapping;

import com.reservas.api.common.web.HostOnlyCookies;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Cookie with the private key of a browser. There is one per company, so two companies on the same domain never
 * share a key.
 */
@Component
public class BrowserKeyCookie {

    private static final String NAME = "booking_access_";
    /** Only how long the browser keeps it. What it opens, and until when, is decided on every request. */
    private static final Duration MAX_AGE = Duration.ofDays(365);

    private final HostOnlyCookies cookies;

    public BrowserKeyCookie(HostOnlyCookies cookies) {
        this.cookies = cookies;
    }

    /** The key this browser sent, or null. It proves nothing until it is checked against a booking. */
    public @Nullable String read(HttpServletRequest request) {
        return cookies.read(request, nameFor(request));
    }

    public void write(HttpServletRequest request, HttpServletResponse response, String browserKey) {
        cookies.write(response, nameFor(request), browserKey, MAX_AGE);
    }

    /** The slug was already checked by PublicCompanyTenantInterceptor. */
    private static String nameFor(HttpServletRequest request) {
        Map<?, ?> variables = (Map<?, ?>) request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        return NAME + variables.get("slug");
    }
}
