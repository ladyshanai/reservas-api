package com.reservas.api.common.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockHttpServletRequest;

/** Which company an address belongs to. */
class CompanyAddressTest {

    private final CompanyAddress addresses =
            new CompanyAddress("reservas.example", URI.create("https://cs.reservas.example"));

    @ParameterizedTest
    @CsvSource({
            "viajes-del-sur.reservas.example, viajes-del-sur",
            "VIAJES.Reservas.Example, viajes",
            "reservas.example,",
            "a.b.reservas.example,",
            "viajes.reservas.example.attacker.example,",
            "viajesreservas.example,",
            "localhost,"})
    void onlyALabelRightUnderTheDomainIsACompany(String host, String slug) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setServerName(host);

        assertThat(addresses.slugOf(request).orElse(null)).isEqualTo(slug);
    }

    @Test
    void whoCameThroughTheMainWebsiteStaysThere() {
        CompanyAddress main = new CompanyAddress("reservas.example", URI.create("https://reservas.example/"));
        MockHttpServletRequest request = new MockHttpServletRequest();

        request.setServerName("Reservas.Example");
        assertThat(main.webOf("viajes", request)).isEqualTo("https://reservas.example");
        for (String host : new String[] {"viajes.reservas.example", "otra.reservas.example", "attacker.example"}) {
            request.setServerName(host);
            assertThat(main.webOf("viajes", request)).isEqualTo("https://viajes.reservas.example");
        }
    }

    @Test
    void theWebsiteOfACompanyKeepsTheProtocolAndThePort() {
        assertThat(addresses.webOf("viajes")).isEqualTo("https://viajes.reservas.example");
        assertThat(new CompanyAddress("localhost", URI.create("http://localhost:5173")).webOf("viajes"))
                .isEqualTo("http://viajes.localhost:5173");
        assertThat(new CompanyAddress("localhost", URI.create("http://127.0.0.1:5173")).webOf("viajes"))
                .isEqualTo("http://viajes.localhost:5173");
    }

    @ParameterizedTest
    @CsvSource({"localhost, https://cs.reservas.example", "otra.example, https://cs.reservas.example",
            "'', https://cs.reservas.example", "servas.example, https://cs.reservas.example"})
    void aDomainOfSomethingElseStopsTheStart(String baseDomain, URI publicUrl) {
        assertThatThrownBy(() -> new CompanyAddress(baseDomain, publicUrl))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("APP_BASE_DOMAIN");
    }
}
