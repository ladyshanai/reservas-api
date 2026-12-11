package com.reservas.api.common.exception;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import com.reservas.api.TestcontainersConfiguration;

/** Every error comes back with the same format, a Spanish message and no internal details. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class GlobalExceptionHandlerTest {

    private final MockMvc mvc;

    GlobalExceptionHandlerTest(MockMvc mvc) {
        this.mvc = mvc;
    }

    @Test
    @WithMockUser
    void unknownRouteGives404InSpanish() throws Exception {
        mvc.perform(get("/api/v1/does-not-exist"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("No encontrado"))
                .andExpect(jsonPath("$.detail").value("El recurso solicitado no existe."))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    @WithMockUser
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
    void unknownCompanyOnSignUpGives404WithBusinessMessage() throws Exception {
        String body = """
                {"companySlug":"no-such-company","name":"X","phone":"1122334455","password":"secure-password-1"}
                """;
        mvc.perform(post("/api/v1/users").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("La empresa indicada no existe o no está activa."));
    }
}
