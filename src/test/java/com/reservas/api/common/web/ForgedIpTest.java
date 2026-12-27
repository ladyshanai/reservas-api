package com.reservas.api.common.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.support.TestData;

/**
 * With the real server, as behind the proxy (which here is this very machine): the proxy adds the address it saw at
 * the end of X-Forwarded-For, and whatever the client wrote before it is worth nothing.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, TestData.class})
class ForgedIpTest {

    private static final String CSRF = "3b1f0a52-5c1e-4c5e-9d6e-0a6f3f0c7b11";

    private final HttpClient http = HttpClient.newHttpClient();
    private final TestData data;
    @LocalServerPort
    private int port;

    ForgedIpTest(TestData data) {
        this.data = data;
    }

    @Test
    void aForgedAddressDoesNotGiveMoreAttempts() throws Exception {
        String slug = data.slugOf(data.newCompany());

        for (int i = 0; i < 10; i++) {
            assertThat(lookUp(slug, "198.51.100." + i, "203.0.113.7")).isEqualTo(404);
        }

        assertThat(lookUp(slug, "198.51.100.99", "203.0.113.7")).isEqualTo(429);
        assertThat(lookUp(slug, "203.0.113.7", "203.0.113.8")).isEqualTo(404);
    }

    private int lookUp(String slug, String forged, String real) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:%d/api/v1/public/companies/%s%s"
                        .formatted(port, slug, "/booking-lookups")))
                .header("Content-Type", "application/json")
                .header("Cookie", "XSRF-TOKEN=" + CSRF).header("X-XSRF-TOKEN", CSRF)
                .header("X-Forwarded-For", forged + ", " + real)
                .header("X-Real-IP", forged).header("Forwarded", "for=" + forged)
                .POST(BodyPublishers.ofString("{\"code\":\"ABCDEFGH\"}")).build();
        HttpResponse<String> response = http.send(request, BodyHandlers.ofString());
        return response.statusCode();
    }
}
