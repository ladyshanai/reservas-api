package com.reservas.api.core.user;

import static com.reservas.api.support.PublicClient.newPhone;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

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
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.jayway.jsonpath.JsonPath;

import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.common.tenant.TenantContext;
import com.reservas.api.core.user.domain.Role;
import com.reservas.api.core.user.domain.User;
import com.reservas.api.core.user.repository.UserRepository;
import com.reservas.api.support.TestData;

import jakarta.servlet.http.Cookie;

/** Guessing passwords of the panel: from one place, from many, against one account or several. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class})
@ExtendWith(OutputCaptureExtension.class)
class LoginLimitsTest {

    private static final String PASSWORD = "secure-password-1";
    private static final String WRONG = "wrong-password-1";
    private static final String HOME = "192.0.2.1";

    private final MockMvc mvc;
    private final TestData data;
    private final UserRepository users;
    private final TenantContext tenantContext;
    private final PasswordEncoder encoder;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    LoginLimitsTest(MockMvc mvc, TestData data, UserRepository users, TenantContext tenantContext,
                    PasswordEncoder encoder, JdbcTemplate jdbc, Clock clock) {
        this.mvc = mvc;
        this.data = data;
        this.users = users;
        this.tenantContext = tenantContext;
        this.encoder = encoder;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    private Long companyId;
    private String phone;

    @BeforeEach
    void setUp() {
        companyId = data.newCompany();
        phone = newAdmin(companyId);
    }

    @Test
    void manyAtOnceFromOnePlaceGetFiveTries() throws Exception {
        List<Integer> answers = atOnce(30, i -> login(companyId, phone, WRONG, HOME, null));

        assertThat(answers.stream().filter(answer -> answer == 401)).hasSize(5);
        assertThat(answers.stream().filter(answer -> answer == 429)).hasSize(25);
        assertThat(login(companyId, phone, PASSWORD, HOME, null).getStatus()).isEqualTo(429);
        // Nobody else can keep the owner out from their own connection.
        assertThat(login(companyId, phone, PASSWORD, "192.0.2.2", null).getStatus()).isEqualTo(201);
    }

    @Test
    void theFifthTryStillWorksAndClearsTheOnesBefore() throws Exception {
        for (int round = 0; round < 2; round++) {
            for (int i = 0; i < 4; i++) {
                assertThat(login(companyId, phone, WRONG, HOME, null).getStatus()).isEqualTo(401);
            }
            assertThat(login(companyId, phone, PASSWORD, HOME, null).getStatus()).isEqualTo(201);
        }
    }

    @Test
    void theBlockEndsOnItsOwn() throws Exception {
        assertThat(statuses(6, i -> login(companyId, phone, WRONG, HOME, null)))
                .containsExactly(401, 401, 401, 401, 401, 429);

        everyWindowEnds();

        assertThat(login(companyId, phone, PASSWORD, HOME, null).getStatus()).isEqualTo(201);
    }

    @Test
    void onePlaceTryingManyAccountsGetsTwentyTriesAndLosesNoneOfThemByGuessingOneRight() throws Exception {
        List<Integer> answers = atOnce(35, i -> login(companyId, newPhone(), WRONG, HOME, null));
        assertThat(answers.stream().filter(answer -> answer == 401)).hasSize(20);
        assertThat(login(companyId, phone, PASSWORD, HOME, null).getStatus()).isEqualTo(429);

        everyWindowEnds();
        statuses(19, i -> login(companyId, newPhone(), WRONG, HOME, null));
        assertThat(login(companyId, phone, PASSWORD, HOME, null).getStatus()).isEqualTo(201);
        assertThat(login(companyId, newPhone(), WRONG, HOME, null).getStatus()).isEqualTo(401);
        assertThat(login(companyId, newPhone(), WRONG, HOME, null).getStatus()).isEqualTo(429);
    }

    @Test
    void aBlockedNetworkWritesNothingHoweverManyPhonesItTries() throws Exception {
        statuses(20, i -> login(companyId, newPhone(), WRONG, "192.0.2.50", null));
        long before = attemptRows();

        List<Integer> answers = statuses(30, i -> login(companyId, newPhone(), WRONG, "192.0.2.50", null));

        assertThat(answers).containsOnly(429);
        assertThat(attemptRows()).isEqualTo(before);
    }

    @Test
    void anAttackFromManyPlacesIsStoppedWithoutLeavingTheOwnerOut() throws Exception {
        Cookie known = deviceOf(login(companyId, phone, PASSWORD, HOME, null));

        List<Integer> answers = atOnce(70, i -> login(companyId, phone, WRONG, "198.51.100." + i, null));

        assertThat(answers.stream().filter(answer -> answer == 401)).hasSize(50);
        assertThat(answers.stream().filter(answer -> answer == 429)).hasSize(20);
        // Not even the right password, from a browser never seen before.
        assertThat(login(companyId, phone, PASSWORD, "203.0.113.1", null).getStatus()).isEqualTo(429);
        // The browser of the owner goes on, wherever it connects from.
        assertThat(login(companyId, phone, PASSWORD, "203.0.113.2", known).getStatus()).isEqualTo(201);

        everyWindowEnds();
        assertThat(login(companyId, phone, PASSWORD, "203.0.113.1", null).getStatus()).isEqualTo(201);
    }

    @Test
    void aKnownBrowserIsNoWayToGuessEither() throws Exception {
        Cookie known = deviceOf(login(companyId, phone, PASSWORD, HOME, null));

        List<Integer> answers = atOnce(25, i -> login(companyId, phone, WRONG, "198.51.100." + i, known));

        assertThat(answers.stream().filter(answer -> answer == 401)).hasSize(10);
    }

    @Test
    void theMarkOfABrowserOnlyWorksForItsAccountAndItsPassword() throws Exception {
        Cookie known = deviceOf(login(companyId, phone, PASSWORD, HOME, null));
        String colleague = newAdmin(companyId);
        String[] parts = known.getValue().split("\\.");
        Cookie longer = new Cookie(known.getName(), parts[0] + "." + (Long.parseLong(parts[1]) + 1) + "." + parts[2]);
        blockFrom(HOME, phone);
        blockFrom(HOME, colleague);

        assertThat(login(companyId, colleague, PASSWORD, HOME, known).getStatus()).isEqualTo(429);
        for (Cookie forged : List.of(longer, new Cookie(known.getName(), "a.b.c"), new Cookie(known.getName(), "x"))) {
            assertThat(login(companyId, phone, PASSWORD, HOME, forged).getStatus()).isEqualTo(429);
        }
        MvcResult loggedIn = perform(companyId, phone, PASSWORD, HOME, known);
        assertThat(loggedIn.getResponse().getStatus()).isEqualTo(201);

        changePassword((MockHttpSession) loggedIn.getRequest().getSession(false), PASSWORD, "another-password-2");
        blockFrom(HOME, phone);
        assertThat(login(companyId, phone, "another-password-2", HOME, known).getStatus()).isEqualTo(429);
    }

    @Test
    void theMarkTravelsInAProtectedCookieAndDoesNotOpenThePanel() throws Exception {
        MockHttpServletResponse response = login(companyId, phone, PASSWORD, HOME, null);

        Cookie known = deviceOf(response);
        assertThat(known.isHttpOnly()).isTrue();
        assertThat(known.getSecure()).isTrue();
        assertThat(known.getAttribute("SameSite")).isEqualTo("Lax");
        assertThat(login(companyId, phone, WRONG, HOME, known).getStatus()).isEqualTo(401);
        assertThat(login(companyId, phone, WRONG, HOME, null).getCookie(known.getName())).isNull();
    }

    @Test
    void aBlockStaysInItsCompany() throws Exception {
        Long another = data.newCompany();
        createAdmin(another, phone); // the same phone, somewhere else
        statuses(20, i -> login(companyId, newPhone(), WRONG, HOME, null));
        atOnce(60, i -> login(companyId, phone, WRONG, "198.51.100." + i, null));

        assertThat(login(companyId, phone, PASSWORD, HOME, null).getStatus()).isEqualTo(429);
        assertThat(login(another, phone, PASSWORD, HOME, null).getStatus()).isEqualTo(201);
    }

    @Test
    void anAccountThatDoesNotExistAnswersExactlyTheSame() throws Exception {
        List<String> existing = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        String nobody = newPhone();
        for (int i = 0; i < 6; i++) {
            existing.add(whatIsSeen(login(companyId, phone, WRONG, HOME, null)));
            missing.add(whatIsSeen(login(companyId, nobody, WRONG, HOME, null)));
        }

        assertThat(missing).isEqualTo(existing);
        assertThat(existing.get(4)).startsWith("401");
        assertThat(existing.get(5)).startsWith("429");
    }

    @Test
    void theLogTellsWhatHappenedWithoutSecretsNorPhones(CapturedOutput log) throws Exception {
        MockHttpServletResponse response = login(companyId, phone, PASSWORD, HOME, null);
        blockFrom(HOME, phone);

        assertThat(log).contains("Ingreso correcto: empresa=" + companyId)
                .contains("Ingreso rechazado: empresa=" + companyId)
                .contains("Ingreso bloqueado por intentos: empresa=" + companyId)
                .doesNotContain(phone).doesNotContain(PASSWORD).doesNotContain(WRONG)
                .doesNotContain(deviceOf(response).getValue());
    }

    @Test
    void theCurrentPasswordCannotBeGuessedWithManyRequestsAtOnce() throws Exception {
        MockHttpSession session = (MockHttpSession) perform(companyId, phone, PASSWORD, HOME, null).getRequest()
                .getSession(false);

        List<Integer> answers = atOnce(25, i -> changePassword(session, WRONG, "another-password-2"));

        assertThat(answers.stream().filter(answer -> answer == 422)).hasSize(5);
        assertThat(answers.stream().filter(answer -> answer == 429)).hasSize(20);
    }

    // ------------------------------------------------------------------ helpers

    @FunctionalInterface
    private interface Request {
        MockHttpServletResponse send(int index) throws Exception;
    }

    private static List<Integer> atOnce(int times, Request request) throws Exception {
        List<Callable<Integer>> calls = IntStream.range(0, times)
                .<Callable<Integer>>mapToObj(i -> () -> request.send(i).getStatus()).toList();
        try (ExecutorService executor = Executors.newFixedThreadPool(times)) {
            return executor.invokeAll(calls).stream().map(Future::resultNow).toList();
        }
    }

    private static List<Integer> statuses(int times, Request request) throws Exception {
        List<Integer> answers = new ArrayList<>();
        for (int i = 0; i < times; i++) {
            answers.add(request.send(i).getStatus());
        }
        return answers;
    }

    private void blockFrom(String ip, String account) throws Exception {
        while (login(companyId, account, WRONG, ip, null).getStatus() != 429) {
            // One more.
        }
    }

    private MockHttpServletResponse login(Long company, String account, String password, String ip, Cookie device)
            throws Exception {
        return perform(company, account, password, ip, device).getResponse();
    }

    private MvcResult perform(Long company, String account, String password, String ip, Cookie device)
            throws Exception {
        var request = post("/api/v1/sessions").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""
                {"companySlug":"%s","phone":"%s","password":"%s"}""".formatted(data.slugOf(company), account, password))
                .with(sent -> {
                    sent.setRemoteAddr(ip);
                    return sent;
                });
        return mvc.perform(device == null ? request : request.cookie(device)).andReturn();
    }

    private MockHttpServletResponse changePassword(MockHttpSession session, String current, String next)
            throws Exception {
        return mvc.perform(put("/api/v1/users/me/password").session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"currentPassword":"%s","newPassword":"%s"}""".formatted(current, next)))
                .andReturn().getResponse();
    }

    private static Cookie deviceOf(MockHttpServletResponse response) {
        return response.getCookie("login_device");
    }

    /** Everything a stranger could compare, but the time of the answer. */
    private static String whatIsSeen(MockHttpServletResponse response) throws Exception {
        return response.getStatus() + " " + JsonPath.read(response.getContentAsString(), "$.title") + " "
                + JsonPath.read(response.getContentAsString(), "$.detail") + " "
                + response.getHeaderNames().stream().sorted().toList();
    }

    private long attemptRows() {
        return jdbc.queryForObject("SELECT count(*) FROM failed_attempt", Long.class);
    }

    private void everyWindowEnds() {
        jdbc.update("UPDATE failed_attempt SET expires_at = ?::timestamptz", Instant.now(clock).toString());
    }

    private String newAdmin(Long company) {
        String account = newPhone();
        createAdmin(company, account);
        return account;
    }

    private void createAdmin(Long company, String account) {
        tenantContext.runAs(company, () -> users.save(
                new User("Admin", account, null, encoder.encode(PASSWORD), Role.ADMIN)));
    }
}
