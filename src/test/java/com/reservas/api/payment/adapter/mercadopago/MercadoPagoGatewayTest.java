package com.reservas.api.payment.adapter.mercadopago;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.lang.Nullable;

import com.jayway.jsonpath.JsonPath;
import com.sun.net.httpserver.HttpServer;

import com.reservas.api.payment.port.AccountTokens;
import com.reservas.api.payment.port.PaymentGateway.CheckoutRequest;

/** What changes once the web is public. The rest is in MercadoPagoFlowTest. */
class MercadoPagoGatewayTest {

    @Test
    void onAPublicPageItAsksToBringTheCustomerBackOnItsOwn() throws Exception {
        AtomicReference<String> sent = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/orders", exchange -> {
            sent.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] answer = "{\"id\":\"ORD1\",\"checkout_url\":\"https://pagar\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(201, answer.length);
            exchange.getResponseBody().write(answer);
            exchange.close();
        });
        server.start();
        try {
            Clock clock = Clock.systemUTC();
            new MercadoPagoGateway(new MercadoPagoApi("http://127.0.0.1:" + server.getAddress().getPort()),
                    new OneAccount(), "https://cs.reservas.example", clock)
                    .createCheckout(new CheckoutRequest("PUBLICA1", "Viaje", new BigDecimal("15000.00"), "ARS",
                            "ana@example.com", "https://sur.reservas.example", "/pago/resultado?codigo=PUBLICA1",
                            clock.instant().plusSeconds(1800)));
        } finally {
            server.stop(0);
        }

        assertThat((String) JsonPath.read(sent.get(), "$.config.online.auto_return")).isEqualTo("all");
        assertThat((String) JsonPath.read(sent.get(), "$.config.online.success_url"))
                .isEqualTo("https://sur.reservas.example/pago/resultado?codigo=PUBLICA1");
    }

    private static final class OneAccount implements AccountTokens {

        @Override
        public AccountToken forNewPayment() {
            return new AccountToken("1", "token");
        }

        @Override
        public AccountToken forPaymentOf(@Nullable String accountId) {
            return forNewPayment();
        }

        @Override
        public AccountToken replacing(AccountToken refused) {
            return refused;
        }
    }
}
