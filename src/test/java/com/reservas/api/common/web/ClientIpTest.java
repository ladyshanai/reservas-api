package com.reservas.api.common.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import jakarta.servlet.http.HttpServletRequest;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.TestcontainersConfiguration;

/** Limits per IP count each customer apart, also behind a reverse proxy. Needs the real server, not MockMvc. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, ClientIpTest.IpController.class})
class ClientIpTest {

    private static final String PATH = "/api/v1/public/test-client-ip";

    private final int port;

    ClientIpTest(@LocalServerPort int port) {
        this.port = port;
    }

    @Test
    void behindTheProxyItIsTheOneOfTheCustomer() throws Exception {
        assertThat(ipSeenWith("203.0.113.7")).isEqualTo("203.0.113.7");
    }

    @Test
    void anAddressInventedByTheCustomerIsIgnored() throws Exception {
        // The customer sent the first one; the proxy added the address it really saw.
        assertThat(ipSeenWith("198.51.100.1, 203.0.113.7")).isEqualTo("203.0.113.7");
    }

    private String ipSeenWith(String forwardedFor) throws Exception {
        try (HttpClient http = HttpClient.newHttpClient()) {
            HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + PATH))
                    .header("X-Forwarded-For", forwardedFor).build();
            return http.send(request, HttpResponse.BodyHandlers.ofString()).body();
        }
    }

    @RestController
    static class IpController {

        @GetMapping(PATH)
        String ip(HttpServletRequest request) {
            return ClientIp.networkOf(request);
        }
    }
}
