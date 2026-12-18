package com.reservas.api.common.web;

import jakarta.servlet.http.HttpServletRequest;

/**
 * IP of the client that sent the request, for usage limits.
 * Behind a reverse proxy (deployment), Spring must be told to trust its X-Forwarded-For header
 * (server.forward-headers-strategy); never read that header by hand, anyone can forge it.
 */
public final class ClientIp {

    private ClientIp() {
    }

    public static String of(HttpServletRequest request) {
        return request.getRemoteAddr();
    }
}
