package com.reservas.api.core.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.common.tenant.TenantContext;
import com.reservas.api.core.user.domain.Role;
import com.reservas.api.core.user.domain.User;
import com.reservas.api.core.user.repository.UserRepository;
import com.reservas.api.support.PublicClient;
import com.reservas.api.support.TestData;

/** Who works in a company, what changes at once for them, and the links to choose a password. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class})
@ExtendWith(OutputCaptureExtension.class)
class TeamTest {

    private static final String TEAM = "/api/v1/admin/team";
    private static final String PASSWORD = "secure-password-1";
    private static final String CHOSEN = "chosen-password-2";
    private static final String NOT_USABLE =
            "Este enlace venció o ya se usó. Pedile otro a quien administra tu empresa.";

    private final MockMvc mvc;
    private final TestData data;
    private final UserRepository users;
    private final TenantContext tenantContext;
    private final PasswordEncoder encoder;
    private final JdbcTemplate jdbc;

    private Long companyId;
    private Long adminId;
    private MockHttpSession admin;

    TeamTest(MockMvc mvc, TestData data, UserRepository users, TenantContext tenantContext, PasswordEncoder encoder,
             JdbcTemplate jdbc) {
        this.mvc = mvc;
        this.data = data;
        this.users = users;
        this.tenantContext = tenantContext;
        this.encoder = encoder;
        this.jdbc = jdbc;
    }

    @BeforeEach
    void company() throws Exception {
        companyId = data.newCompany();
        String phone = PublicClient.newPhone();
        adminId = account(phone, Role.ADMIN);
        admin = session(phone, PASSWORD);
    }

    @Test
    void whoeverIsInvitedChoosesTheirPasswordAndGetsIn(CapturedOutput output) throws Exception {
        String phone = PublicClient.newPhone();
        ResultActions invited = invite(phone, "OPERATOR", PASSWORD).andExpect(status().isCreated())
                .andExpect(jsonPath("$.member.role").value("OPERATOR"))
                .andExpect(jsonPath("$.member.pending").value(true))
                .andExpect(jsonPath("$.link.url").value(
                        startsWith("http://" + data.slugOf(companyId) + ".localhost:5173/admin/acceso#clave=")));
        String key = keyOf(invited, "$.link.url");

        login(phone, PASSWORD).andExpect(status().isUnauthorized());
        lookUp(key).andExpect(status().isOk()).andExpect(jsonPath("$.phone").value(phone));
        choose(key, CHOSEN).andExpect(status().isNoContent());

        MockHttpSession operator = session(phone, CHOSEN);
        perform(get("/api/v1/users/me"), operator).andExpect(jsonPath("$.role").value("OPERATOR"));
        perform(get(TEAM), operator).andExpect(status().isForbidden());
        perform(get(TEAM), admin).andExpect(jsonPath("$[*].pending", containsInAnyOrder(false, false)));

        choose(key, "another-password-3").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value(NOT_USABLE));
        lookUp(key).andExpect(status().isNotFound());
        assertThat(output).doesNotContain(key).doesNotContain(CHOSEN).doesNotContain(phone);
        assertThat(jdbc.queryForList("SELECT key_hash FROM account_link", String.class)).doesNotContain(key);
    }

    @Test
    void invitingNeedsThePasswordAndValidData() throws Exception {
        String phone = PublicClient.newPhone();
        invite(phone, "ADMIN", "wrong-password").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors.currentPassword").exists());
        invite("123", "ADMIN", PASSWORD).andExpect(status().is4xxClientError());
        invite(phone, "OWNER", PASSWORD).andExpect(status().isBadRequest());
        perform(get(TEAM), admin).andExpect(jsonPath("$", hasSize(1)));

        invite(phone, "ADMIN", PASSWORD).andExpect(status().isCreated());
        invite("+54 9 " + phone, "OPERATOR", PASSWORD).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors.phone").exists());
    }

    @Test
    void aLinkExpiresAndANewOneReplacesTheOldOne() throws Exception {
        String phone = PublicClient.newPhone();
        Long operatorId = account(phone, Role.OPERATOR);
        String first = keyOf(newLink(operatorId, PASSWORD).andExpect(status().isCreated()), "$.url");
        String second = keyOf(newLink(operatorId, PASSWORD), "$.url");

        lookUp(first).andExpect(status().isNotFound());
        lookUp(second).andExpect(status().isOk());

        jdbc.update("UPDATE account_link SET expires_at = now() - interval '1 second' WHERE user_id = ?", operatorId);
        choose(second, CHOSEN).andExpect(status().isNotFound());
        // The old password is good until the link is used.
        login(phone, PASSWORD).andExpect(status().isCreated());
        newLink(operatorId, "wrong-password").andExpect(status().isUnprocessableContent());
    }

    @Test
    void recoveringAPasswordClosesTheOpenSessions() throws Exception {
        String phone = PublicClient.newPhone();
        Long operatorId = account(phone, Role.OPERATOR);
        MockHttpSession open = session(phone, PASSWORD);

        choose(keyOf(newLink(operatorId, PASSWORD), "$.url"), CHOSEN).andExpect(status().isNoContent());

        perform(get("/api/v1/users/me"), open).andExpect(status().isUnauthorized());
        login(phone, PASSWORD).andExpect(status().isUnauthorized());
        session(phone, CHOSEN);
    }

    @Test
    void aLinkIsOnlyGoodInItsCompany() throws Exception {
        Long operatorId = account(PublicClient.newPhone(), Role.OPERATOR);
        String key = keyOf(newLink(operatorId, PASSWORD), "$.url");
        PublicClient elsewhere = PublicClient.of(mvc, data.slugOf(data.newCompany()));

        elsewhere.send("/account-links/lookups", "{\"key\":\"" + key + "\"}").andExpect(status().isNotFound());
        lookUp(key).andExpect(status().isOk());
    }

    @Test
    void usedTwiceAtOnceOnlyOnePasswordStays() throws Exception {
        String key = keyOf(newLink(account(PublicClient.newPhone(), Role.OPERATOR), PASSWORD), "$.url");

        assertThat(atOnce(() -> statusOf(choose(key, CHOSEN)), () -> statusOf(choose(key, "other-password-3"))))
                .containsExactlyInAnyOrder(204, 404);
    }

    @Test
    void aNewRoleAndADeactivationCountFromTheNextRequest() throws Exception {
        String phone = PublicClient.newPhone();
        Long memberId = account(phone, Role.ADMIN);
        MockHttpSession member = session(phone, PASSWORD);
        perform(get(TEAM), member).andExpect(status().isOk());

        change(memberId, "{\"role\":\"OPERATOR\"}").andExpect(status().isUnprocessableContent());
        change(memberId, "{\"role\":\"OPERATOR\",\"currentPassword\":\"" + PASSWORD + "\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("OPERATOR"));
        perform(get(TEAM), member).andExpect(status().isForbidden());
        perform(get("/api/v1/admin/offerings"), member).andExpect(status().isOk());

        String key = keyOf(newLink(memberId, PASSWORD), "$.url");
        change(memberId, "{\"active\":false}").andExpect(status().isOk());
        perform(get("/api/v1/users/me"), member).andExpect(status().isUnauthorized());
        lookUp(key).andExpect(status().isNotFound());
        newLink(memberId, PASSWORD).andExpect(status().isUnprocessableContent());

        change(memberId, "{\"active\":true}").andExpect(status().isUnprocessableContent());
        change(memberId, "{\"active\":true,\"currentPassword\":\"" + PASSWORD + "\"}").andExpect(status().isOk());
        // Whatever link was handed over before stays dead.
        lookUp(key).andExpect(status().isNotFound());
    }

    @Test
    void nobodyChangesTheirOwnAccountNorOneOfAnotherCompany() throws Exception {
        change(adminId, "{\"active\":false}").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail", containsString("Tu propia cuenta")));
        newLink(adminId, PASSWORD).andExpect(status().isUnprocessableContent());

        Long stranger = data.admin(data.newCompany()).userId();
        change(stranger, "{\"active\":false}").andExpect(status().isNotFound());
        newLink(stranger, PASSWORD).andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("SELECT active FROM users WHERE id = ?", Boolean.class, stranger)).isTrue();
    }

    @Test
    void twoAdministratorsCannotDeactivateEachOther() throws Exception {
        String phone = PublicClient.newPhone();
        Long otherId = account(phone, Role.ADMIN);
        MockHttpSession other = session(phone, PASSWORD);
        String off = "{\"active\":false}";

        // The one who lost the race is told so, or already has no session.
        List<Integer> answers = atOnce(() -> statusOf(changeAs(admin, otherId, off)),
                () -> statusOf(changeAs(other, adminId, off)));

        assertThat(answers).contains(200).containsAnyOf(401, 422);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE company_id = ? AND active", Long.class,
                companyId)).isEqualTo(1);
    }

    @Test
    void theSessionOnlyWorksAtTheAddressOfItsCompany() throws Exception {
        String own = data.slugOf(companyId) + ".localhost";
        String foreign = data.slugOf(data.newCompany()) + ".localhost";

        meAt(foreign).andExpect(status().isUnauthorized());
        // Nor does visiting the other address close it.
        meAt(own).andExpect(status().isOk());
        meAt("localhost").andExpect(status().isOk());
    }

    // ------------------------------------------------------------------ helpers

    private ResultActions meAt(String host) throws Exception {
        return perform(get("/api/v1/users/me").with(request -> {
            request.setServerName(host);
            return request;
        }), admin);
    }

    private Long account(String phone, Role role) {
        return tenantContext.runAs(companyId, () -> users.save(
                new User("Test member", phone, null, encoder.encode(PASSWORD), role))).getId();
    }

    private ResultActions invite(String phone, String role, String password) throws Exception {
        return perform(json(post(TEAM), """
                {"name":"Ana Pérez","phone":"%s","role":"%s","currentPassword":"%s"}"""
                .formatted(phone, role, password)), admin);
    }

    private ResultActions change(Long userId, String body) throws Exception {
        return changeAs(admin, userId, body);
    }

    private ResultActions changeAs(MockHttpSession session, Long userId, String body) throws Exception {
        return perform(json(patch(TEAM + "/{id}", userId), body), session);
    }

    private ResultActions newLink(Long userId, String password) throws Exception {
        return perform(json(post(TEAM + "/{id}/links", userId), "{\"currentPassword\":\"" + password + "\"}"), admin);
    }

    private ResultActions lookUp(String key) throws Exception {
        return mvc.perform(json(post(link("/lookups")), "{\"key\":\"" + key + "\"}"));
    }

    private ResultActions choose(String key, String password) throws Exception {
        return mvc.perform(json(put(link("/password")), """
                {"key":"%s","newPassword":"%s"}""".formatted(key, password)));
    }

    private String link(String path) {
        return "/api/v1/public/companies/" + data.slugOf(companyId) + "/account-links" + path;
    }

    private ResultActions login(String phone, String password) throws Exception {
        return mvc.perform(json(post("/api/v1/sessions"), """
                {"companySlug":"%s","phone":"%s","password":"%s"}"""
                .formatted(data.slugOf(companyId), phone, password)));
    }

    private MockHttpSession session(String phone, String password) throws Exception {
        return (MockHttpSession) login(phone, password).andExpect(status().isCreated())
                .andReturn().getRequest().getSession(false);
    }

    private ResultActions perform(AbstractMockHttpServletRequestBuilder<?> request, MockHttpSession session)
            throws Exception {
        return mvc.perform(request.session(session));
    }

    private static AbstractMockHttpServletRequestBuilder<?> json(AbstractMockHttpServletRequestBuilder<?> request,
                                                                 String body) {
        return request.with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static String keyOf(ResultActions result, String path) throws Exception {
        String url = JsonPath.read(result.andReturn().getResponse().getContentAsString(), path);
        return url.substring(url.indexOf("#clave=") + "#clave=".length());
    }

    private static int statusOf(ResultActions result) {
        return result.andReturn().getResponse().getStatus();
    }

    @SafeVarargs
    private static List<Integer> atOnce(Callable<Integer>... actions) throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(actions.length)) {
            List<Integer> results = new ArrayList<>();
            for (Future<Integer> done : pool.invokeAll(List.of(actions))) {
                results.add(done.get());
            }
            return results;
        }
    }
}
