package com.reservas.api.common.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.core.company.domain.Company;
import com.reservas.api.core.company.repository.CompanyRepository;
import com.reservas.api.core.user.service.RegistrationService;

/** Phone + password login, session, CSRF, roles and attempt limit. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@TestPropertySource(properties = {
        "app.initial-admin.company-slug=" + SecurityTest.CS,
        "app.initial-admin.name=Carlos",
        "app.initial-admin.phone=2475 99-0000",
        "app.initial-admin.password=test-admin-password"
})
class SecurityTest {

    static final String CS = "cs-viajes-y-comisiones";
    private static final String PASSWORD = "secure-password-1";
    private static final String GENERIC_MESSAGE = "Teléfono o contraseña incorrectos.";
    /** Each test uses its own phones so attempt counters are not shared. */
    private static final AtomicInteger SEQUENCE = new AtomicInteger(10_000);

    private final MockMvc mvc;
    private final RegistrationService registration;
    private final CompanyRepository companies;

    SecurityTest(MockMvc mvc, RegistrationService registration, CompanyRepository companies) {
        this.mvc = mvc;
        this.registration = registration;
        this.companies = companies;
    }

    @Test
    void theInitialAdminIsCreatedAndCanLogIn() throws Exception {
        login(CS, "2475990000", "test-admin-password")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    void aSuccessfulLoginKeepsTheSessionOpen() throws Exception {
        String phone = newCustomer(CS);

        MockHttpSession session = sessionOf(login(CS, phone, PASSWORD).andExpect(status().isCreated()));

        mvc.perform(get("/api/v1/users/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("CUSTOMER"));
    }

    @Test
    void logoutClosesTheSession() throws Exception {
        MockHttpSession session = sessionOf(login(CS, newCustomer(CS), PASSWORD));

        mvc.perform(delete("/api/v1/sessions/current").session(session).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/users/me").session(session))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void wrongPasswordAndUnknownPhoneGiveTheSameError() throws Exception {
        String phone = newCustomer(CS);

        login(CS, phone, "wrong-password")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value(GENERIC_MESSAGE));
        login(CS, nextPhone(), PASSWORD)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value(GENERIC_MESSAGE));
    }

    @Test
    void aUserOfAnotherCompanyCannotLogInToCs() throws Exception {
        String otherCompany = "other-" + SEQUENCE.incrementAndGet();
        companies.save(new Company(otherCompany, "Other company"));
        String phone = newCustomer(otherCompany);

        login(otherCompany, phone, PASSWORD).andExpect(status().isCreated());
        login(CS, phone, PASSWORD).andExpect(status().isUnauthorized());
    }

    @Test
    void loginIsBlockedAfterFiveFailures() throws Exception {
        String phone = newCustomer(CS);
        for (int i = 0; i < 5; i++) {
            login(CS, phone, "wrong-password-" + i).andExpect(status().isUnauthorized());
        }

        // Not even the right password gets in while blocked.
        login(CS, phone, PASSWORD).andExpect(status().isTooManyRequests());
    }

    @Test
    void thePhoneIsNormalizedRegardlessOfFormat() throws Exception {
        String digits = nextPhone();
        String formatted = digits.substring(0, 4) + " " + digits.substring(4, 6) + "-" + digits.substring(6);
        registration.registerCustomer(CS, "Formatted customer", formatted, null, PASSWORD);

        login(CS, digits, PASSWORD).andExpect(status().isCreated());
    }

    @Test
    void withoutASessionTheApiAnswers401() throws Exception {
        mvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.title").value("No autenticado"));
    }

    @Test
    void aPostWithoutCsrfTokenIsRejected() throws Exception {
        mvc.perform(post("/api/v1/sessions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(CS, "2475990000", "test-admin-password")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Acceso denegado"));
    }

    @Test
    void aCustomerCannotAccessTheAdminArea() throws Exception {
        MockHttpSession session = sessionOf(login(CS, newCustomer(CS), PASSWORD));

        mvc.perform(get("/api/v1/admin/anything").session(session))
                .andExpect(status().isForbidden());
    }

    @Test
    void signUpIgnoresASentRoleAndCreatesACustomer() throws Exception {
        String phone = nextPhone();
        String body = """
                {"companySlug":"%s","name":"Intruder","phone":"%s","password":"%s","role":"ADMIN"}
                """.formatted(CS, phone, PASSWORD);

        mvc.perform(post("/api/v1/users").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("CUSTOMER"));
    }

    @Test
    void signUpRejectsADuplicatedPhoneAndAShortPassword() throws Exception {
        String phone = newCustomer(CS);

        mvc.perform(post("/api/v1/users").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(signUpBody(phone, PASSWORD)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Ya existe una cuenta con ese teléfono."));
        mvc.perform(post("/api/v1/users").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(signUpBody(nextPhone(), "short")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").value("La contraseña debe tener entre 8 y 72 caracteres"));
    }

    // ------------------------------------------------------------------ helpers

    private ResultActions login(String company, String phone, String password) throws Exception {
        return mvc.perform(post("/api/v1/sessions").with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(loginBody(company, phone, password)));
    }

    private static MockHttpSession sessionOf(ResultActions result) {
        return (MockHttpSession) result.andReturn().getRequest().getSession(false);
    }

    private String newCustomer(String company) {
        String phone = nextPhone();
        registration.registerCustomer(company, "Customer " + phone, phone, null, PASSWORD);
        return phone;
    }

    private static String nextPhone() {
        return "11" + String.format("%08d", SEQUENCE.incrementAndGet());
    }

    private static String loginBody(String company, String phone, String password) {
        return """
                {"companySlug":"%s","phone":"%s","password":"%s"}
                """.formatted(company, phone, password);
    }

    private static String signUpBody(String phone, String password) {
        return """
                {"companySlug":"%s","name":"Customer","phone":"%s","password":"%s"}
                """.formatted(CS, phone, password);
    }
}
