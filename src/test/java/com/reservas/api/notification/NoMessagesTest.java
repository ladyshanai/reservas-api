package com.reservas.api.notification;

import static com.reservas.api.support.PublicClient.codeOf;
import static com.reservas.api.support.PublicClient.newPhone;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.notification.adapter.NoMessageSender;
import com.reservas.api.notification.adapter.SimulatedMessageSender;
import com.reservas.api.notification.port.MessageDeliveryException;
import com.reservas.api.notification.port.MessageSender;
import com.reservas.api.support.PublicClient;
import com.reservas.api.support.TestData;

/** NOTIFICATIONS_PROVIDER=none: bookings work the same and nobody is promised a message. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class})
@TestPropertySource(properties = "app.notifications.provider=none")
class NoMessagesTest {

    private final MockMvc mvc;
    private final TestData data;
    private final Clock clock;
    private final MessageSender sender;

    NoMessagesTest(MockMvc mvc, TestData data, Clock clock, MessageSender sender) {
        this.mvc = mvc;
        this.data = data;
        this.clock = clock;
        this.sender = sender;
    }

    @Test
    void theWebOffersNoChannelAndBookingsAreMadeAllTheSame() throws Exception {
        Long companyId = data.newCompany();
        Offering doorToDoor = data.fixedPriceOffering(companyId);
        data.rate(companyId, doorToDoor, "15000.00", LocalDate.now(clock).minusDays(1));
        Slot slot = data.slot(companyId, doorToDoor, LocalDate.now(clock).plusDays(7), 4);
        PublicClient client = PublicClient.of(mvc, data.slugOf(companyId));

        client.read("").andExpect(status().isOk())
                .andExpect(jsonPath("$.messageChannels").isArray())
                .andExpect(jsonPath("$.messageChannels").isEmpty());
        String code = codeOf(client.send("/bookings", """
                {"slotId":%d,"seats":1,"originAddress":"Av. Siempreviva 742, Rojas",
                 "destinationAddress":"Av. Corrientes 1234, CABA",
                 "customer":{"name":"%s","phone":"%s"}}
                """.formatted(slot.getId(), PublicClient.NAME, newPhone())).andExpect(status().isCreated()));

        client.open(code).andExpect(status().isOk());
    }

    @Test
    void nothingPretendsToSend() {
        assertThat(sender).isInstanceOf(NoMessageSender.class);
        assertThat(sender.isEnabled()).isFalse();
        assertThatThrownBy(() -> sender.send(null)).isInstanceOf(MessageDeliveryException.class);
    }

    @Test
    void theSimulatedProviderOffersNoChannelEither() {
        assertThat(new SimulatedMessageSender().channels()).isEmpty();
    }
}
