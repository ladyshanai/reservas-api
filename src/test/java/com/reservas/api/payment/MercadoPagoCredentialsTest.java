package com.reservas.api.payment;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;

import com.reservas.api.common.security.SecretCipher;
import com.reservas.api.payment.adapter.mercadopago.MercadoPagoNotificationController;
import com.reservas.api.payment.port.AccountTokens;

/** Without its credentials the app does not start, instead of failing when a customer wants to pay. */
class MercadoPagoCredentialsTest {

    private static final String KEY = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";

    @ParameterizedTest
    @CsvSource({"'', secreto, firma, " + KEY + ", MP_CLIENT_ID", "app, '', firma, " + KEY + ", MP_CLIENT_SECRET",
            "app, secreto, '', " + KEY + ", MP_WEBHOOK_SECRET", "app, secreto, firma, '', APP_ENCRYPTION_KEY"})
    void allAreNeeded(String clientId, String clientSecret, String webhookSecret, String key, String missing) {
        new ApplicationContextRunner().withUserConfiguration(OnlyMercadoPago.class)
                .withPropertyValues("app.payments.provider=mercadopago", "app.public-url=http://localhost:5173",
                        "app.payments.mercadopago.api-url=http://localhost",
                        "app.payments.mercadopago.auth-url=http://localhost",
                        "app.payments.mercadopago.test-accounts=false",
                        "app.payments.mercadopago.client-id=" + clientId,
                        "app.payments.mercadopago.client-secret=" + clientSecret,
                        "app.payments.mercadopago.webhook-secret=" + webhookSecret, "app.encryption-key=" + key)
                .run(context -> assertThat(context).getFailure().rootCause().hasMessageContaining(missing));
    }

    @Configuration(proxyBeanMethods = false)
    @Import(SecretCipher.class)
    @ComponentScan(basePackageClasses = MercadoPagoNotificationController.class,
            excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE,
                    classes = MercadoPagoNotificationController.class))
    static class OnlyMercadoPago {

        @Bean
        Clock clock() {
            return Clock.systemUTC();
        }

        @Bean
        AccountTokens tokens() {
            return org.mockito.Mockito.mock(AccountTokens.class);
        }
    }
}
