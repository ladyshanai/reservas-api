package com.reservas.api.payment.adapter.mercadopago;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.function.Supplier;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.reservas.api.payment.port.PaymentProviderException;

/** Calls to Mercado Pago: how long to wait, and what of each failure can be told and logged. */
@Component
@ConditionalOnProperty(name = "app.payments.provider", havingValue = "mercadopago")
class MercadoPagoApi {

    private static final Logger log = LoggerFactory.getLogger(MercadoPagoApi.class);

    private static final Pattern ERROR_CODE = Pattern.compile("\"(?:code|error)\"\\s*:\\s*\"([a-z0-9_]{1,80})\"");
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    /** Two calls in a row still fit in the 22 seconds Mercado Pago waits for the answer to a notice. */
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(8);

    private final RestClient client;

    MercadoPagoApi(@Value("${app.payments.mercadopago.api-url}") String apiUrl) {
        JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build());
        requests.setReadTimeout(READ_TIMEOUT);
        this.client = RestClient.builder().baseUrl(apiUrl).requestFactory(requests)
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    /** Each request carries its own token, if it needs one: there is none for the whole server. */
    RestClient client() {
        return client;
    }

    <T> T call(Supplier<T> request) {
        T answer;
        try {
            answer = request.get();
        } catch (HttpClientErrorException.NotFound e) {
            throw new NotFoundException(e);
        } catch (HttpClientErrorException.Unauthorized e) {
            log.warn("Mercado Pago no aceptó el permiso de la cuenta {}", errorCodes(e.getResponseBodyAsString()));
            throw new TokenRefusedException(e);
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
    static List<String> errorCodes(String body) {
        return ERROR_CODE.matcher(body).results().map(code -> code.group(1)).toList();
    }

    static PaymentProviderException unexpected(String reason) {
        log.error("Respuesta inesperada de Mercado Pago: {}", reason);
        return new PaymentProviderException(new IllegalStateException(reason));
    }

    static final class NotFoundException extends PaymentProviderException {

        private NotFoundException(Throwable cause) {
            super(cause);
        }
    }

    /** The token expired, or the owner of the account took it back. */
    static final class TokenRefusedException extends PaymentProviderException {

        private TokenRefusedException(Throwable cause) {
            super(cause);
        }
    }
}
