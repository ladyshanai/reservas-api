package com.reservas.api.payment.adapter.mercadopago;

import com.reservas.api.common.exception.InvalidFieldException;
import com.reservas.api.payment.adapter.mercadopago.MercadoPagoOrder.*;
import com.reservas.api.payment.port.PaymentGateway;
import com.reservas.api.payment.port.PaymentProviderException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.math.RoundingMode;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * Charges with Mercado Pago: Checkout Pro over the Orders API. The customer pays on Mercado Pago's page, so card
 * data never touches this app. The access token only goes in the header of these calls and is never logged.
 */
@Component
@ConditionalOnProperty(name = "app.payments.provider", havingValue = "mercadopago")
public class MercadoPagoGateway implements PaymentGateway {

    private static final Logger log = LoggerFactory.getLogger(MercadoPagoGateway.class);

    private static final String ORDERS = "/v1/orders";
    private static final String IDEMPOTENCY_KEY = "X-Idempotency-Key";
    /** Cash paid at a store may take days to arrive, and a booking only holds its place for a while. */
    private static final List<String> NOT_ALLOWED_TYPES = List.of("ticket");
    private static final Set<HttpStatusCode> REFUSED =
            Set.of(HttpStatus.BAD_REQUEST, HttpStatus.CONFLICT, HttpStatus.UNPROCESSABLE_CONTENT);
    private static final Pattern ERROR_CODE = Pattern.compile("\"code\"\\s*:\\s*\"([a-z0-9_]{1,80})\"");
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    /** Two calls in a row still fit in the 22 seconds Mercado Pago waits for the answer to a notice. */
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(8);

    private final RestClient api;
    private final String publicUrl;
    /** Mercado Pago only brings the customer back on its own to a public https page: not to localhost. */
    private final @Nullable String autoReturn;
    private final Clock clock;

    public MercadoPagoGateway(@Value("${app.payments.mercadopago.api-url}") String apiUrl,
                              @Value("${app.payments.mercadopago.access-token}") String accessToken,
                              @Value("${app.public-url}") String publicUrl, Clock clock) {
        if (accessToken.isBlank()) {
            throw new IllegalStateException("Falta MP_ACCESS_TOKEN para cobrar con Mercado Pago.");
        }
        JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build());
        requests.setReadTimeout(READ_TIMEOUT);
        this.api = RestClient.builder().baseUrl(apiUrl).requestFactory(requests)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .build();
        this.publicUrl = publicUrl.replaceAll("/+$", "");
        this.autoReturn = publicUrl.startsWith("https://") ? "all" : null;
        this.clock = clock;
    }

    @Override
    public String provider() {
        return "MERCADO_PAGO";
    }

    @Override
    public Checkout createCheckout(CheckoutRequest request) {
        if (request.payerEmail() == null || request.payerEmail().isBlank()) {
            throw new InvalidFieldException("email", "Ingresá un email para recibir el comprobante de Mercado Pago.");
        }
        String amount = request.amount().setScale(2, RoundingMode.UNNECESSARY).toPlainString();
        String returnUrl = publicUrl + request.returnPath();
        NewOrder order = new NewOrder("online", "manual", request.bookingCode(), amount, timeLeft(request),
                new Payer(request.payerEmail().trim()), List.of(new Item(request.description(), amount, 1)),
                new Config(new Online(returnUrl, returnUrl, returnUrl, autoReturn), new PaymentMethod(NOT_ALLOWED_TYPES)));
        MercadoPagoOrder created = call(() -> api.post().uri(ORDERS)
                .header(IDEMPOTENCY_KEY, UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON).body(order)
                .retrieve().body(MercadoPagoOrder.class));
        if (created.id() == null || created.checkoutUrl() == null) {
            throw unexpected("la orden creada no trae su identificador o su página de pago");
        }
        return new Checkout(created.id(), created.checkoutUrl());
    }

    @Override
    public PaymentOutcome outcomeOf(Charge charge) {
        MercadoPagoOrder order;
        try {
            order = call(() -> api.get().uri(ORDERS + "/{id}", charge.externalId())
                    .retrieve().body(MercadoPagoOrder.class));
        } catch (OrderNotFoundException e) {
            log.warn("Mercado Pago no conoce una orden guardada: se toma como cerrada sin pagar.");
            return PaymentOutcome.CLOSED;
        }
        requireSame(charge, order);
        return outcomeOf(order.status());
    }

    /** Only an order nobody paid can be cancelled. When Mercado Pago refuses, the order itself says why. */
    @Override
    public PaymentOutcome close(Charge charge) {
        try {
            call(() -> api.post().uri(ORDERS + "/{id}/cancel", charge.externalId())
                    .header(IDEMPOTENCY_KEY, UUID.randomUUID().toString())
                    .retrieve()
                    .onStatus(REFUSED::contains, (request, response) -> { })
                    .toBodilessEntity());
        } catch (OrderNotFoundException e) {
            log.debug("La orden no existe: se confirma al consultarla.");
        }
        return outcomeOf(charge);
    }

    /** An empty body asks for the whole amount. Mercado Pago refuses to refund twice, whatever the key. */
    @Override
    public RefundOutcome refund(Charge charge) {
        boolean accepted = call(() -> api.post().uri(ORDERS + "/{id}/refund", charge.externalId())
                .header(IDEMPOTENCY_KEY, UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .retrieve()
                .onStatus(REFUSED::contains, (request, response) ->
                        log.warn("Mercado Pago no aceptó una devolución ({} {})", response.getStatusCode().value(),
                                errorCodes(new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8))))
                .toBodilessEntity()).getStatusCode().is2xxSuccessful();
        // Refused also when it was already refunded: the order tells which one it is.
        if (outcomeOf(charge) == PaymentOutcome.REFUNDED) {
            return RefundOutcome.DONE;
        }
        return accepted ? RefundOutcome.IN_PROCESS : RefundOutcome.REFUSED;
    }

    private PaymentOutcome outcomeOf(String status) {
        return switch (status == null ? "" : status) {
            case "created", "action_required" -> PaymentOutcome.OPEN;
            case "processing" -> PaymentOutcome.IN_PROCESS;
            // Also when only a part was refunded: the booking stays paid.
            case "processed" -> PaymentOutcome.APPROVED;
            case "failed", "canceled", "expired" -> PaymentOutcome.CLOSED;
            case "refunded" -> PaymentOutcome.REFUNDED;
            case "charged_back" -> PaymentOutcome.DISPUTED;
            default -> throw unexpected("estado de orden desconocido: " + status);
        };
    }

    /** The order must be the one made for this booking, for its whole price. */
    private static void requireSame(Charge charge, MercadoPagoOrder order) {
        boolean same = charge.externalId().equalsIgnoreCase(order.id())
                && charge.bookingCode().equals(order.externalReference())
                && order.totalAmount() != null && order.totalAmount().compareTo(charge.amount()) == 0
                && (order.currency() == null || order.currency().equals(charge.currency()));
        if (!same) {
            throw unexpected("la orden no coincide con la reserva");
        }
    }

    /** Time until the booking expires, as an ISO 8601 duration in whole minutes. */
    private String timeLeft(CheckoutRequest request) {
        long minutes = ChronoUnit.MINUTES.between(clock.instant(), request.expiresAt());
        return "PT" + Math.max(1, minutes) + "M";
    }

    private static <T> T call(Supplier<T> request) {
        T answer;
        try {
            answer = request.get();
        } catch (HttpClientErrorException.NotFound e) {
            throw new OrderNotFoundException(e);
        } catch (RestClientResponseException e) {
            // The body may repeat the customer's data: only the status and the error codes go to the log.
            log.error("Mercado Pago respondió {} {}", e.getStatusCode().value(),
                    errorCodes(e.getResponseBodyAsString()));
            throw new PaymentProviderException(e);
        } catch (RestClientException e) {
            log.error("Mercado Pago no respondió ({})", e.getClass().getSimpleName());
            throw new PaymentProviderException(e);
        }
        if (answer == null) {
            throw unexpected("respuesta vacía");
        }
        return answer;
    }

    /** Only the codes, such as "invalid_credentials": they never carry data. */
    private static List<String> errorCodes(String body) {
        return ERROR_CODE.matcher(body).results().map(code -> code.group(1)).toList();
    }

    private static PaymentProviderException unexpected(String reason) {
        log.error("Respuesta inesperada de Mercado Pago: {}", reason);
        return new PaymentProviderException(new IllegalStateException(reason));
    }

    private static final class OrderNotFoundException extends PaymentProviderException {

        private OrderNotFoundException(Throwable cause) {
            super(cause);
        }
    }
}
