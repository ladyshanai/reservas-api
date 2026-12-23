package com.reservas.api.core.rate;

import static com.reservas.api.support.AuthHelper.as;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.support.TestData;

/** The company loads prices for every service: one per date, or one per size for parcels. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class})
class AdminRatesByOptionTest {

    private final MockMvc mvc;
    private final TestData data;
    private final Clock clock;

    AdminRatesByOptionTest(MockMvc mvc, TestData data, Clock clock) {
        this.mvc = mvc;
        this.data = data;
        this.clock = clock;
    }

    private LocalDate tomorrow;
    private AuthenticatedUser admin;
    private Offering doorToDoor;
    private Offering parcel;
    private Offering exclusive;

    @BeforeEach
    void setUp() {
        tomorrow = LocalDate.now(clock).plusDays(1);
        Long companyId = data.newCompany();
        admin = data.admin(companyId);
        doorToDoor = data.fixedPriceOffering(companyId);
        parcel = data.parcelOffering(companyId, doorToDoor);
        exclusive = data.exclusiveOffering(companyId);
    }

    @Test
    void parcelsTakeOnePricePerSizeOnTheSameDate() throws Exception {
        create(parcel, "{\"variant\":\"SMALL\",\"amount\":3000,\"validFrom\":\"%s\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.variant").value("SMALL"));
        create(parcel, "{\"variant\":\"LARGE\",\"amount\":9000,\"validFrom\":\"%s\"}")
                .andExpect(status().isCreated());
        create(parcel, "{\"variant\":\"SMALL\",\"amount\":3100,\"validFrom\":\"%s\"}")
                .andExpect(status().isConflict());

        mvc.perform(get("/api/v1/admin/offerings/{id}/rates", parcel.getId()).with(as(admin)))
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void theExclusiveTripAndDoorToDoorHaveASinglePrice() throws Exception {
        create(exclusive, "{\"amount\":95000,\"validFrom\":\"%s\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.variant").value("STANDARD"));
        create(doorToDoor, "{\"variant\":\"STANDARD\",\"amount\":10000,\"validFrom\":\"%s\"}")
                .andExpect(status().isCreated());
    }

    @Test
    void optionsThatTheServiceDoesNotHaveAreRejected() throws Exception {
        create(doorToDoor, "{\"variant\":\"SMALL\",\"amount\":10000,\"validFrom\":\"%s\"}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Ese servicio no tiene precio para la opción elegida."));
        create(parcel, "{\"amount\":3000,\"validFrom\":\"%s\"}")
                .andExpect(status().isUnprocessableContent());
        create(parcel, "{\"variant\":\"SMALL\",\"amount\":0,\"validFrom\":\"%s\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.amount").value("El precio debe ser mayor a cero"));
        create(parcel, "{\"variant\":\"small; drop\",\"amount\":3000,\"validFrom\":\"%s\"}")
                .andExpect(status().isBadRequest());
    }

    private ResultActions create(Offering offering, String jsonTemplate) throws Exception {
        return mvc.perform(post("/api/v1/admin/offerings/{id}/rates", offering.getId()).with(as(admin)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(jsonTemplate.formatted(tomorrow)));
    }
}
