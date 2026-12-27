package com.reservas.api.payment.adapter.mercadopago;

import java.time.Clock;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.util.UriComponentsBuilder;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.security.SecretCipher;
import com.reservas.api.common.web.PublicApi;
import com.reservas.api.payment.port.PaymentAccountProvider;
import com.reservas.api.payment.port.PaymentProviderException;

/**
 * Connects the Mercado Pago account of each company to the application of the platform (OAuth with PKCE). Its owner
 * accepts on Mercado Pago's page; here only the resulting tokens arrive, and they are never logged.
 */
@Component
@ConditionalOnProperty(name = "app.payments.provider", havingValue = "mercadopago")
class MercadoPagoAccounts implements PaymentAccountProvider {

    private static final Logger log = LoggerFactory.getLogger(MercadoPagoAccounts.class);
    /** The owner took the permissions back, or they expired. Any other error is a problem of this server. */
    private static final Set<String> REJECTED = Set.of("invalid_grant", "unauthorized_client");
    private static final String ARGENTINA = "MLA";

    private final MercadoPagoApi api;
    private final String authUrl;
    private final String clientId;
    private final String clientSecret;
    private final boolean isTest;
    private final String redirectUrl;
    private final Clock clock;

    MercadoPagoAccounts(MercadoPagoApi api, SecretCipher cipher,
                        @Value("${app.payments.mercadopago.auth-url}") String authUrl,
                        @Value("${app.payments.mercadopago.client-id}") String clientId,
                        @Value("${app.payments.mercadopago.client-secret}") String clientSecret,
                        @Value("${app.payments.mercadopago.test-accounts}") boolean isTest,
                        @Value("${app.public-url}") String publicUrl, Clock clock) {
        require(clientId, "MP_CLIENT_ID");
        require(clientSecret, "MP_CLIENT_SECRET");
        if (!cipher.hasKey()) {
            throw new IllegalStateException(
                    "Falta APP_ENCRYPTION_KEY para guardar los permisos de las cuentas de Mercado Pago.");
        }
        this.api = api;
        this.authUrl = authUrl;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.isTest = isTest;
        this.redirectUrl = publicUrl.replaceAll("/+$", "") + PublicApi.PAYMENT_ACCOUNT_CALLBACK;
        this.clock = clock;
    }

    private static void require(String value, String variable) {
        if (value.isBlank()) {
            throw new IllegalStateException("Falta " + variable + " para cobrar con Mercado Pago.");
        }
    }

    @Override
    public boolean needsAccounts() {
        return true;
    }

    @Override
    public String authorizationUrl(String state, String challenge) {
        return UriComponentsBuilder.fromUriString(authUrl)
                .queryParam("client_id", "{client}").queryParam("response_type", "code").queryParam("platform_id", "mp")
                .queryParam("state", "{state}").queryParam("redirect_uri", "{redirect}")
                .queryParam("code_challenge", "{challenge}").queryParam("code_challenge_method", "S256")
                .encode().buildAndExpand(clientId, state, redirectUrl, challenge).toUriString();
    }

    @Override
    public Grant redeem(String code, String verifier) {
        Token token;
        try {
            token = request(new TokenRequest(clientId, clientSecret, "authorization_code", code, redirectUrl, verifier,
                    null, isTest ? true : null));
        } catch (GrantRejectedException e) {
            throw new BusinessRuleException("Mercado Pago no aceptó la conexión. Empezá de nuevo.");
        }
        Owner owner = ownerOf(token);
        if (owner.site() != null && !ARGENTINA.equals(owner.site())) {
            throw new BusinessRuleException("La cuenta de Mercado Pago tiene que ser de Argentina.");
        }
        return grant(token, owner.nickname());
    }

    @Override
    public Grant renew(String refreshToken) {
        return grant(request(new TokenRequest(clientId, clientSecret, "refresh_token", null, null, null, refreshToken,
                null)), null);
    }

    private Token request(TokenRequest body) {
        Token token = api.call(() -> {
            try {
                return api.client().post().uri("/oauth/token").contentType(MediaType.APPLICATION_JSON).body(body)
                        .retrieve().body(Token.class);
            } catch (HttpClientErrorException e) {
                if (e.getStatusCode() == HttpStatus.BAD_REQUEST
                        && MercadoPagoApi.errorCodes(e.getResponseBodyAsString()).stream().anyMatch(REJECTED::contains)) {
                    throw new GrantRejectedException();
                }
                throw e;
            }
        });
        if (token.accessToken() == null || token.refreshToken() == null || token.userId() == null
                || token.expiresIn() <= 0) {
            throw MercadoPagoApi.unexpected("faltan datos en los permisos de una cuenta");
        }
        return token;
    }

    /** Only to show whose account it is: without it the connection goes on. */
    private Owner ownerOf(Token token) {
        try {
            return api.call(() -> api.client().get().uri("/users/me")
                    .headers(headers -> headers.setBearerAuth(token.accessToken())).retrieve().body(Owner.class));
        } catch (PaymentProviderException e) {
            log.warn("Mercado Pago no dijo de quién es la cuenta conectada.");
            return new Owner(null, null);
        }
    }

    private Grant grant(Token token, @Nullable String holder) {
        return new Grant(token.userId(), holder == null || holder.length() > 160 ? null : holder, token.live(),
                token.accessToken(), token.refreshToken(), clock.instant().plusSeconds(token.expiresIn()));
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private record TokenRequest(@JsonProperty("client_id") String clientId,
                                @JsonProperty("client_secret") String clientSecret,
                                @JsonProperty("grant_type") String grantType, @Nullable String code,
                                @JsonProperty("redirect_uri") @Nullable String redirectUri,
                                @JsonProperty("code_verifier") @Nullable String codeVerifier,
                                @JsonProperty("refresh_token") @Nullable String refreshToken,
                                @JsonProperty("test_token") @Nullable Boolean testToken) {

        /** Keeps the secrets out of logs. */
        @Override
        public String toString() {
            return "TokenRequest[" + grantType + "]";
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Token(@JsonProperty("access_token") String accessToken,
                         @JsonProperty("refresh_token") String refreshToken,
                         @JsonProperty("user_id") String userId, @JsonProperty("expires_in") long expiresIn,
                         @JsonProperty("live_mode") boolean live) {

        /** Keeps the tokens out of logs. */
        @Override
        public String toString() {
            return "Token[" + userId + "]";
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Owner(@Nullable String nickname, @JsonProperty("site_id") @Nullable String site) {
    }
}
