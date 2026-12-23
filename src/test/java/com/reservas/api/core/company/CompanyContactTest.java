package com.reservas.api.core.company;

import static com.reservas.api.support.AuthHelper.as;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import com.reservas.api.support.TestData;

/** WhatsApp and email the company publishes: edited in the panel, seen by everyone on the website. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class})
class CompanyContactTest {

    private static final String URL = "/api/v1/admin/company/contact";

    private final MockMvc mvc;
    private final TestData data;

    CompanyContactTest(MockMvc mvc, TestData data) {
        this.mvc = mvc;
        this.data = data;
    }

    private Long companyId;
    private AuthenticatedUser admin;

    @BeforeEach
    void setUp() {
        companyId = data.newCompany();
        admin = data.admin(companyId);
    }

    @Test
    void whatTheAdminSavesIsWhatVisitorsSee() throws Exception {
        mvc.perform(get(URL).with(as(admin))).andExpect(status().isOk())
                .andExpect(jsonPath("$.whatsapp").value(nullValue()))
                .andExpect(jsonPath("$.email").value(nullValue()));

        update("{\"whatsapp\":\"+54 9 2475 40-8616\",\"email\":\"hola@empresa.com.ar\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.whatsapp").value("2475408616"));

        mvc.perform(get(URL).with(as(admin))).andExpect(jsonPath("$.whatsapp").value("2475408616"));
        visitorsSee(companyId).andExpect(jsonPath("$.whatsapp").value("2475408616"))
                .andExpect(jsonPath("$.email").value("hola@empresa.com.ar"));
    }

    @Test
    void whatIsLeftBlankStopsBeingShown() throws Exception {
        update("{\"whatsapp\":\"2475408616\",\"email\":\"hola@empresa.com.ar\"}").andExpect(status().isOk());

        update("{\"whatsapp\":\"  \",\"email\":\"\"}").andExpect(status().isOk());

        visitorsSee(companyId).andExpect(jsonPath("$.whatsapp").value(nullValue()))
                .andExpect(jsonPath("$.email").value(nullValue()));
    }

    @Test
    void rejectsDataNobodyCouldBeReachedAt() throws Exception {
        update("{\"whatsapp\":\"408616\",\"email\":\"hola\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.whatsapp").exists())
                .andExpect(jsonPath("$.errors.email").value("El email no es válido"));

        visitorsSee(companyId).andExpect(jsonPath("$.whatsapp").value(nullValue()));
    }

    @Test
    void eachCompanyOnlyChangesItsOwn() throws Exception {
        Long otherId = data.newCompany();

        update("{\"whatsapp\":\"2475408616\"}").andExpect(status().isOk());

        visitorsSee(otherId).andExpect(jsonPath("$.whatsapp").value(nullValue()));
    }

    @Test
    void needsASessionAndCsrf() throws Exception {
        mvc.perform(get(URL)).andExpect(status().isUnauthorized());
        mvc.perform(put(URL).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(put(URL).with(as(admin)).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    private ResultActions update(String body) throws Exception {
        return mvc.perform(put(URL).with(as(admin)).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions visitorsSee(Long id) throws Exception {
        return mvc.perform(get("/api/v1/public/companies/{slug}", data.slugOf(id))).andExpect(status().isOk());
    }
}
