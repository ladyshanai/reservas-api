package com.reservas.api.payment.adapter.mercadopago;

import com.reservas.api.common.exception.InvalidFieldException;
import com.reservas.api.payment.adapter.mercadopago.MercadoPagoOrder.*;
import com.reservas.api.payment.adapter.mercadopago.MercadoPagoApi.NotFoundException;
import com.reservas.api.payment.adapter.mercadopago.MercadoPagoApi.TokenRefusedException;
import com.reservas.api.payment.port.AccountTokens;
import com.reservas.api.payment.port.AccountTokens.AccountToken;
import com.reservas.api.payment.port.PaymentGateway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Charges with Mercado Pago: Checkout Pro over the Orders API. The customer pays on Mercado Pago's page, so card
 * data never touches this app. Each order belongs to the account of its company, whose token only goes in the header of
 * these calls and is never logged.
 */
@Component
@ConditionalOnProperty(name = "app.payments.provider", havingValue = "mercadopago")
class MercadoPagoGateway implements PaymentGateway {

    private static final Logger log = LoggerFactory.getLogger(MercadoPagoGateway.class);

    static final String PROVIDER = "MERCADO_PAGO";
    private static final String ORDERS = "/v1/orders";
    private static final String IDEMPOTENCY_KEY = "X-Idempotency-Key";
    /** Cash paid at a store may take days to arrive, and a booking only holds its place for a while. */
    private static final List<String> NOT_ALLOWED_TYPES = List.of("ticket");
    private static final Set<HttpStatusCode> REFUSED =
            Set.of(HttpStatus.BAD_REQUEST, HttpStatus.CONFLICT, HttpStatus.UNPROCESSABLE_CONTENT);

    private final MercadoPagoApi api;
    private final AccountTokens tokens;
    /** Mercado Pago only brings the customer back on its own to a public https page: not to localhost. */
    private final @Nullable String autoReturn;
    private final Clock clock;

    MercadoPagoGateway(MercadoPagoApi api, AccountTokens tokens, @Value("${app.public-url}") String publicUrl,
                       Clock clock) {
        this.api = api;
        this.tokens = tokens;
        this.autoReturn = publicUrl.startsWith("https://") ? "all" : null;
        this.clock = clock;
    }

    @Override
    public String provider() {
        return PROVIDER;
    }

    @Override
    public Checkout createCheckout(CheckoutRequest request) {
        if (request.payerEmail() == null || request.payerEmail().isBlank()) {
            throw new InvalidFieldException("email", "Ingresá un email para recibir el comprobante de Mercado Pago.");
        }
        String amount = request.amount().setScale(2, RoundingMode.UNNECESSARY).toPlainString();
        String returnUrl = request.webAddress() + request.returnPath();
        NewOrder order = new NewOrder("online", "manual", request.bookingCode(), amount, timeLeft(request),
                new Payer(request.payerEmail().trim()), List.of(new Item(request.description(), amount, 1)),
                new Config(new Online(returnUrl, returnUrl, returnUrl, autoReturn), new PaymentMethod(NOT_ALLOWED_TYPES)));
        AccountToken account = tokens.forNewPayment();
        MercadoPagoOrder created = call(account, MercadoPagoGateway::order, () -> api.client().post().uri(ORDERS)
                .header(IDEMPOTENCY_KEY, UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON).body(order));
        if (created.id() == null || created.checkoutUrl() == null) {
            throw MercadoPagoApi.unexpected("la orden creada no trae su identificador o su página de pago");
        }
        return new Checkout(created.id(), created.checkoutUrl(), account.accountId());
    }

    @Override
    public PaymentOutcome outcomeOf(Charge charge) {
        MercadoPagoOrder order;
        try {
            order = call(accountOf(charge), MercadoPagoGateway::order,
                    () -> api.client().get().uri(ORDERS + "/{id}", charge.externalId()));
        } catch (NotFoundException e) {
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
            call(accountOf(charge), request -> request.retrieve()
                            .onStatus(REFUSED::contains, (sent, response) -> { })
                            .toBodilessEntity(),
                    () -> api.client().post().uri(ORDERS + "/{id}/cancel", charge.externalId())
                            .header(IDEMPOTENCY_KEY, UUID.randomUUID().toString()));
        } catch (NotFoundException e) {
            log.debug("La orden no existe: se confirma al consultarla.");
        }
        return outcomeOf(charge);
    }

    /** An empty body asks for the whole amount. Mercado Pago refuses to refund twice, whatever the key. */
    @Override
    public RefundOutcome refund(Charge charge) {
        boolean accepted = call(accountOf(charge), request -> request.retrieve()
                        .onStatus(REFUSED::contains, (sent, response) ->
                                log.warn("Mercado Pago no aceptó una devolución ({} {})",
                                        response.getStatusCode().value(), MercadoPagoApi.errorCodes(
                                                new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8))))
                        .toBodilessEntity(),
                () -> api.client().post().uri(ORDERS + "/{id}/refund", charge.externalId())
                        .header(IDEMPOTENCY_KEY, UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)).getStatusCode().is2xxSuccessful();
        // Refused also when it was already refunded: the order tells which one it is.
        if (outcomeOf(charge) == PaymentOutcome.REFUNDED) {
            return RefundOutcome.DONE;
        }
        return accepted ? RefundOutcome.IN_PROCESS : RefundOutcome.REFUSED;
    }

    /** The one that collects it, even if the company were to connect another one later. */
    private AccountToken accountOf(Charge charge) {
        return tokens.forPaymentOf(charge.accountId());
    }

    private static MercadoPagoOrder order(RestClient.RequestHeadersSpec<?> request) {
        return request.retrieve().body(MercadoPagoOrder.class);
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
            default -> throw MercadoPagoApi.unexpected("estado de orden desconocido: " + status);
        };
    }

    /** The order must be the one made for this booking, for its whole price. */
    private static void requireSame(Charge charge, MercadoPagoOrder order) {
        boolean same = charge.externalId().equalsIgnoreCase(order.id())
                && charge.bookingCode().equals(order.externalReference())
                && order.totalAmount() != null && order.totalAmount().compareTo(charge.amount()) == 0
                && (order.currency() == null || order.currency().equals(charge.currency()));
        if (!same) {
            throw MercadoPagoApi.unexpected("la orden no coincide con la reserva");
        }
        if (order.userId() != null && !order.userId().equals(charge.accountId())) {
            // Its documentation does not say clearly whose id it is, so it only leaves a trace.
            log.warn("La orden figura a nombre de otra cuenta de Mercado Pago que la conectada.");
        }
    }

    /** Time until the booking expires, as an ISO 8601 duration in whole minutes. */
    private String timeLeft(CheckoutRequest request) {
        long minutes = ChronoUnit.MINUTES.between(clock.instant(), request.expiresAt());
        return "PT" + Math.max(1, minutes) + "M";
    }

    /** With another token if the first one expired. A second refusal is an error. */
    private <T> T call(AccountToken token, Function<RestClient.RequestHeadersSpec<?>, T> read,
                       Supplier<RestClient.RequestHeadersSpec<?>> request) {
        try {
            return once(token, read, request);
        } catch (TokenRefusedException e) {
            return once(tokens.replacing(token), read, request);
        }
    }

    private <T> T once(AccountToken token, Function<RestClient.RequestHeadersSpec<?>, T> read,
                       Supplier<RestClient.RequestHeadersSpec<?>> request) {
        return api.call(() -> read.apply(request.get().headers(headers -> headers.setBearerAuth(token.value()))));
    }
}
