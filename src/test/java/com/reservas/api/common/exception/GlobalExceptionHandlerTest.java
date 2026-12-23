package com.reservas.api.common.exception;

import static com.reservas.api.support.AuthHelper.as;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.support.TestData;

/** Every error comes back with the same format, a Spanish message and no internal details. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class})
class GlobalExceptionHandlerTest {

    private final MockMvc mvc;
    private final TestData data;

    GlobalExceptionHandlerTest(MockMvc mvc, TestData data) {
        this.mvc = mvc;
        this.data = data;
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void unknownRouteGives404InSpanish() throws Exception {
        mvc.perform(get("/api/v1/does-not-exist"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("No encontrado"))
                .andExpect(jsonPath("$.detail").value("El recurso solicitado no existe."))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void unsupportedMethodGives405InSpanish() throws Exception {
        mvc.perform(put("/api/v1/users/me").with(csrf()))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.title").value("Método no permitido"));
    }

    @Test
    void unreadableBodyGives400WithoutInternalDetails() throws Exception {
        mvc.perform(post("/api/v1/sessions").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("El pedido no es válido."));
    }

    @Test
    void validationErrorsAreListedPerField() throws Exception {
        mvc.perform(post("/api/v1/sessions").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Hay datos inválidos en el pedido."))
                .andExpect(jsonPath("$.errors.companySlug").value("La empresa es obligatoria"))
                .andExpect(jsonPath("$.errors.phone").value("El teléfono es obligatorio"));
    }

    @Test
    void unknownCompanyOnThePublicApiGives404WithBusinessMessage() throws Exception {
        mvc.perform(get("/api/v1/public/companies/{slug}/offerings", "no-such-company"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("La empresa indicada no existe o no está activa."));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"text\":\"a\\u0000\",\"page\":0,\"size\":5}",
            "{\"from\":\"+999999999-01-01\",\"page\":0,\"size\":5}"})
    void aValueTheDatabaseCannotStoreGives400(String body) throws Exception {
        mvc.perform(post("/api/v1/admin/parcel-searches").with(as(data.admin(data.newCompany()))).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Hay datos inválidos en el pedido."));
    }

    @Test
    void aDateBeyondTheCalendarGives400() throws Exception {
        mvc.perform(get("/api/v1/public/companies/{slug}/parcel-calendar", data.slugOf(data.newCompany()))
                        .param("from", LocalDate.MAX.toString()).param("to", LocalDate.MAX.toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Hay datos inválidos en el pedido."));
    }
}
