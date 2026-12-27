package com.reservas.api.common.config;

import java.net.URI;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Stops the application at startup if a simulated provider is chosen while the web is published on a real
 * domain: it would confirm bookings without charging them, or write messages to the log that nobody receives.
 * To publish it without automatic messages there is {@code NOTIFICATIONS_PROVIDER=none}.
 */
@Component
public class SimulatedProvidersCheck {

    private static final String SIMULATED = "simulated";
    private static final Set<String> LOCAL_HOSTS = Set.of("localhost", "127.0.0.1");

    public SimulatedProvidersCheck(@Value("${app.public-url}") URI publicUrl,
                                   @Value("${app.payments.provider}") String paymentsProvider,
                                   @Value("${app.notifications.provider}") String notificationsProvider) {
        if (publicUrl.getHost() != null && LOCAL_HOSTS.contains(publicUrl.getHost())) {
            return;
        }
        rejectSimulated("PAYMENTS_PROVIDER", paymentsProvider, publicUrl);
        rejectSimulated("NOTIFICATIONS_PROVIDER", notificationsProvider, publicUrl);
    }

    private static void rejectSimulated(String variable, String provider, URI publicUrl) {
        if (SIMULATED.equals(provider)) {
            throw new IllegalStateException(
                    "%s=simulated es solo para desarrollo y la web está publicada en %s. Configurá el proveedor real."
                            .formatted(variable, publicUrl));
        }
    }
}
