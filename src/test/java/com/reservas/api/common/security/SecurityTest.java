package com.reservas.api.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.common.domain.PhoneNumber;
import com.reservas.api.common.tenant.TenantContext;
import com.reservas.api.core.company.domain.Company;
import com.reservas.api.core.company.repository.CompanyRepository;
import com.reservas.api.core.user.domain.Role;
import com.reservas.api.core.user.domain.User;
import com.reservas.api.core.user.repository.UserRepository;

/** Admin phone + password login, session, CSRF and attempt limit. Customers have no account. */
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
    private final CompanyRepository companies;
    private final UserRepository users;
    private final TenantContext tenantContext;
    private final PasswordEncoder passwordEncoder;
    private final JdbcTemplate jdbc;

    SecurityTest(MockMvc mvc, CompanyRepository companies, UserRepository users, TenantContext tenantContext,
                 PasswordEncoder passwordEncoder, JdbcTemplate jdbc) {
        this.mvc = mvc;
        this.companies = companies;
        this.users = users;
        this.tenantContext = tenantContext;
        this.passwordEncoder = passwordEncoder;
        this.jdbc = jdbc;
    }

    @Test
    void theInitialAdminIsCreatedAndCanLogIn() throws Exception {
        login(CS, "2475990000", "test-admin-password")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    void aSuccessfulLoginKeepsTheSessionOpen() throws Exception {
        String phone = newAdmin(CS);

        MockHttpSession session = sessionOf(login(CS, phone, PASSWORD).andExpect(status().isCreated()));

        mvc.perform(get("/api/v1/users/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    void logoutClosesTheSession() throws Exception {
        MockHttpSession session = sessionOf(login(CS, newAdmin(CS), PASSWORD));

        mvc.perform(delete("/api/v1/sessions/current").session(session).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/users/me").session(session))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void deactivatingAUserClosesTheirSessionAtOnceAndForGood() throws Exception {
        String phone = newAdmin(CS);
        MockHttpSession session = sessionOf(login(CS, phone, PASSWORD));
        MockHttpSession colleague = sessionOf(login(CS, newAdmin(CS), PASSWORD));

        jdbc.update("UPDATE users SET active = FALSE WHERE phone = ?", phone);

        me(session).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.title").value("No autenticado"));
        assertThat(session.isInvalid()).isTrue();
        me(colleague).andExpect(status().isOk());
    }

    @Test
    void deactivatingACompanyClosesTheSessionsOfItsPanel() throws Exception {
        String company = "closed-" + SEQUENCE.incrementAndGet();
        companies.save(new Company(company, "Closed company"));
        MockHttpSession session = sessionOf(login(company, newAdmin(company), PASSWORD));
        MockHttpSession writing = sessionOf(login(company, newAdmin(company), PASSWORD));
        MockHttpSession elsewhere = sessionOf(login(CS, newAdmin(CS), PASSWORD));

        jdbc.update("UPDATE company SET active = FALSE WHERE slug = ?", company);

        me(session).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/admin/blocked-periods").session(writing).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"startDate":"2030-05-01","endDate":"2030-05-02","reason":"Test"}"""))
                .andExpect(status().isUnauthorized());
        me(elsewhere).andExpect(status().isOk());
    }

    @Test
    void aClosedSessionStillReachesThePublicPagesAndTheLogin() throws Exception {
        String phone = newAdmin(CS);
        MockHttpSession session = sessionOf(login(CS, phone, PASSWORD));
        jdbc.update("UPDATE users SET active = FALSE WHERE phone = ?", phone);

        mvc.perform(get("/api/v1/public/companies/" + CS).session(session)).andExpect(status().isOk());
        login(CS, newAdmin(CS), PASSWORD).andExpect(status().isCreated());
    }

    @Test
    void wrongPasswordAndUnknownPhoneGiveTheSameError() throws Exception {
        String phone = newAdmin(CS);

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
        String phone = newAdmin(otherCompany);

        login(otherCompany, phone, PASSWORD).andExpect(status().isCreated());
        login(CS, phone, PASSWORD).andExpect(status().isUnauthorized());
    }

    @Test
    void loginIsBlockedAfterFiveFailures() throws Exception {
        String phone = newAdmin(CS);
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
        createAdmin(CS, formatted);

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
    void thereIsNoSignUpAnymore() throws Exception {
        String body = """
                {"companySlug":"%s","name":"Intruder","phone":"%s","password":"%s","role":"ADMIN"}
                """.formatted(CS, nextPhone(), PASSWORD);

        mvc.perform(post("/api/v1/users").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void changingThePasswordReplacesTheOldOneAndClosesTheOtherSessions() throws Exception {
        String phone = newAdmin(CS);
        MockHttpSession here = sessionOf(login(CS, phone, PASSWORD));
        MockHttpSession otherDevice = sessionOf(login(CS, phone, PASSWORD));
        MockHttpSession someoneElse = sessionOf(login(CS, newAdmin(CS), PASSWORD));

        changePassword(here, PASSWORD, "another-password-2").andExpect(status().isNoContent());

        me(here).andExpect(status().isOk());
        me(someoneElse).andExpect(status().isOk());
        me(otherDevice).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.title").value("No autenticado"));
        login(CS, phone, PASSWORD).andExpect(status().isUnauthorized());
        me(sessionOf(login(CS, phone, "another-password-2").andExpect(status().isCreated())))
                .andExpect(status().isOk());
    }

    @Test
    void theNewPasswordMustBeValid() throws Exception {
        String phone = newAdmin(CS);
        MockHttpSession session = sessionOf(login(CS, phone, PASSWORD));

        changePassword(session, PASSWORD, "corta").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.newPassword").value("Usá al menos 10 caracteres"));
        changePassword(session, PASSWORD, "ñ".repeat(40)).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors.newPassword").value("La contraseña es muy larga"));
        changePassword(session, PASSWORD, PASSWORD).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors.newPassword").exists());
        login(CS, phone, PASSWORD).andExpect(status().isCreated());
    }

    @Test
    void theCurrentPasswordIsRequiredAndCannotBeGuessed() throws Exception {
        String phone = newAdmin(CS);
        MockHttpSession session = sessionOf(login(CS, phone, PASSWORD));

        for (int i = 0; i < 5; i++) {
            changePassword(session, "wrong-password", "another-password-2")
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.errors.currentPassword").value("La contraseña actual no es correcta."));
        }
        changePassword(session, PASSWORD, "another-password-2").andExpect(status().isTooManyRequests());
        me(session).andExpect(status().isOk());
        login(CS, phone, PASSWORD).andExpect(status().isCreated());
    }

    @Test
    void changingThePasswordNeedsASession() throws Exception {
        mvc.perform(put("/api/v1/users/me/password").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{}")).andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------ helpers

    private ResultActions changePassword(MockHttpSession session, String current, String next) throws Exception {
        return mvc.perform(put("/api/v1/users/me/password").session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"currentPassword":"%s","newPassword":"%s"}""".formatted(current, next)));
    }

    private ResultActions me(MockHttpSession session) throws Exception {
        return mvc.perform(get("/api/v1/users/me").session(session));
    }

    private ResultActions login(String company, String phone, String password) throws Exception {
        return mvc.perform(post("/api/v1/sessions").with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(loginBody(company, phone, password)));
    }

    private static MockHttpSession sessionOf(ResultActions result) {
        return (MockHttpSession) result.andReturn().getRequest().getSession(false);
    }

    private String newAdmin(String company) {
        String phone = nextPhone();
        createAdmin(company, phone);
        return phone;
    }

    private void createAdmin(String company, String phone) {
        Long companyId = companies.getActiveBySlug(company).getId();
        tenantContext.runAs(companyId, () -> users.save(new User("Admin " + phone, PhoneNumber.normalize(phone),
                null, passwordEncoder.encode(PASSWORD), Role.ADMIN)));
    }

    private static String nextPhone() {
        return "11" + String.format("%08d", SEQUENCE.incrementAndGet());
    }

    private static String loginBody(String company, String phone, String password) {
        return """
                {"companySlug":"%s","phone":"%s","password":"%s"}
                """.formatted(company, phone, password);
    }
}
