package com.reservas.api.common.web;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.HexFormat;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Where the client that sent the request connects from, for usage limits.
 * Behind a reverse proxy, Tomcat already replaced the address with the one in X-Forwarded-For
 * (server.forward-headers-strategy), only when the proxy is in the internal network.
 * Never read that header by hand, anyone can forge it.
 */
public final class ClientIp {

    private ClientIp() {
    }

    /**
     * The IP or, in IPv6, its /64 network. Any home connection owns a whole /64, so
     * counting each address apart would be no limit at all.
     */
    public static String networkOf(HttpServletRequest request) {
        return network(request.getRemoteAddr());
    }

    static String network(String ip) {
        if (ip.indexOf(':') < 0) {
            return ip;
        }
        try {
            // An address, never a name: nothing is looked up. The interface ("%eth0") says nothing here.
            InetAddress address = InetAddress.getByName(ip.replaceAll("%.*", ""));
            return address.getAddress().length == 4 ? address.getHostAddress()
                    : HexFormat.of().formatHex(address.getAddress(), 0, 8) + "/64";
        } catch (UnknownHostException e) {
            return ip;
        }
    }
}
