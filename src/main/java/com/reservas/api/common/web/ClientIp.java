package com.reservas.api.common.web;

import jakarta.servlet.http.HttpServletRequest;

/**
 * IP of the client that sent the request, for usage limits.
 * Behind a reverse proxy, Tomcat already replaced the address with the one in X-Forwarded-For
 * (server.forward-headers-strategy), only when the proxy is in the internal network.
 * Never read that header by hand, anyone can forge it.
 */
public final class ClientIp {

    private ClientIp() {
    }

    public static String of(HttpServletRequest request) {
        return request.getRemoteAddr();
    }
}
