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

import com.reservas.api.payment.adapter.mercadopago.MercadoPagoNotificationController;

/** Without its credentials the app does not start, instead of failing when a customer wants to pay. */
class MercadoPagoCredentialsTest {

    @ParameterizedTest
    @CsvSource({"'', secreto, MP_ACCESS_TOKEN", "token, '', MP_WEBHOOK_SECRET"})
    void bothAreNeeded(String accessToken, String webhookSecret, String missing) {
        new ApplicationContextRunner().withUserConfiguration(OnlyMercadoPago.class)
                .withPropertyValues("app.payments.provider=mercadopago", "app.public-url=http://localhost:5173",
                        "app.payments.mercadopago.api-url=http://localhost",
                        "app.payments.mercadopago.access-token=" + accessToken,
                        "app.payments.mercadopago.webhook-secret=" + webhookSecret)
                .run(context -> assertThat(context).getFailure().rootCause().hasMessageContaining(missing));
    }

    @Configuration(proxyBeanMethods = false)
    @ComponentScan(basePackageClasses = MercadoPagoNotificationController.class,
            excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE,
                    classes = MercadoPagoNotificationController.class))
    static class OnlyMercadoPago {

        @Bean
        Clock clock() {
            return Clock.systemUTC();
        }
    }
}
