package com.reservas.api.platform;

import static com.reservas.api.support.AuthHelper.as;
import static com.reservas.api.support.PublicClient.newPhone;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.payment.service.PaymentExpiryJob;
import com.reservas.api.support.PublicClient;
import com.reservas.api.support.TestData;

/** Creating, suspending and reactivating companies from the console of the server. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class})
class PlatformCommandsTest {

    private final PlatformCommands commands;
    private final MockMvc mvc;
    private final TestData data;
    private final JdbcTemplate jdbc;
    private final PaymentExpiryJob expiryJob;
    private final Clock clock;

    private String slug;

    PlatformCommandsTest(PlatformCommands commands, MockMvc mvc, TestData data, JdbcTemplate jdbc,
                         PaymentExpiryJob expiryJob, Clock clock) {
        this.commands = commands;
        this.mvc = mvc;
        this.data = data;
        this.jdbc = jdbc;
        this.expiryJob = expiryJob;
        this.clock = clock;
    }

    @BeforeEach
    void address() {
        slug = "empresa-" + UUID.randomUUID().toString().substring(0, 8);
    }

    @Test
    void aNewCompanyStartsCompleteAndClosed() throws Exception {
        Result result = create(slug, newPhone());

        assertThat(result.exitCode()).isZero();
        assertThat(result.text()).contains("http://" + slug + ".localhost:5173/admin/acceso#clave=");
        mvc.perform(get("/api/v1/public/companies/" + slug)).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Viajes del Sur"));
        assertThat(jdbc.queryForList("SELECT code || ' ' || status || ' ' || pricing_mode FROM offering"
                + " WHERE company_id = ? ORDER BY code", String.class, companyId()))
                .containsExactly("DOOR_TO_DOOR DISABLED FIXED", "EXCLUSIVE DISABLED FIXED", "PARCEL DISABLED QUOTED");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM company_settings WHERE company_id = ?", Long.class,
                companyId())).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT online_payments_allowed FROM company WHERE slug = ?", Boolean.class,
                slug)).isFalse();
        assertThat(jdbc.queryForMap("SELECT role, active, password_set FROM users WHERE company_id = ?", companyId()))
                .containsEntry("role", "ADMIN").containsEntry("active", true).containsEntry("password_set", false);
    }

    @Test
    void itsAdministratorSeesWhatIsLeftToLoad() throws Exception {
        create(slug, newPhone());
        AuthenticatedUser admin = data.admin(companyId());

        mvc.perform(get("/api/v1/admin/company/setup").with(as(admin))).andExpect(status().isOk())
                .andExpect(jsonPath("$.brand").value(false)).andExpect(jsonPath("$.contact").value(false))
                .andExpect(jsonPath("$.routes").value(false)).andExpect(jsonPath("$.services").value(false))
                .andExpect(jsonPath("$.schedules").value(false)).andExpect(jsonPath("$.rates").value(false))
                .andExpect(jsonPath("$.payments").value(false));

        jdbc.update("UPDATE company SET primary_color = '#1D4ED8', email = 'hola@sur.example' WHERE slug = ?", slug);
        jdbc.update("UPDATE offering SET status = 'ENABLED' WHERE company_id = ? AND code = 'EXCLUSIVE'", companyId());
        data.route(companyId(), "Rojas a Capital");

        mvc.perform(get("/api/v1/admin/company/setup").with(as(admin)))
                .andExpect(jsonPath("$.brand").value(true)).andExpect(jsonPath("$.contact").value(true))
                .andExpect(jsonPath("$.routes").value(true)).andExpect(jsonPath("$.services").value(true))
                .andExpect(jsonPath("$.schedules").value(false));
    }

    @ParameterizedTest
    @ValueSource(strings = {"www", "api", "ab", "Con-Mayusculas", "con espacio", "a--b", "-abc", "sur.example"})
    void anAddressThatCannotBeUsedCreatesNothing(String address) {
        long before = companies();

        assertThat(create(address, newPhone()).exitCode()).isEqualTo(1);
        assertThat(companies()).isEqualTo(before);
    }

    @Test
    void ifAnyStepFailsNothingIsLeft() {
        assertThat(create(slug, "123").exitCode()).isEqualTo(1);
        assertThat(run("--comando=crear-empresa", "--direccion=" + slug, "--nombre=Sur").exitCode()).isEqualTo(1);
        assertThat(run("--comando=crear-empresa", "--direccion=" + slug, "--nombre=Exprés del Sur".replace("é", "\uFFFD"),
                "--administrador=Ana", "--telefono=" + newPhone()).text()).contains("no entendió los acentos");
        // The very last step: the link of the administrator.
        jdbc.execute("ALTER TABLE account_link RENAME TO account_link_gone");
        try {
            assertThatThrownBy(() -> create(slug, newPhone()))
                    .isInstanceOf(RuntimeException.class);
        } finally {
            jdbc.execute("ALTER TABLE account_link_gone RENAME TO account_link");
        }

        assertThat(jdbc.queryForObject("SELECT count(*) FROM company WHERE slug = ?", Long.class, slug)).isZero();
        assertThat(create(slug, newPhone()).exitCode()).isZero();
    }

    @Test
    void theSameAddressTwiceAtOnceGivesOneCompany() throws Exception {
        List<Callable<Integer>> both = List.of(() -> create(slug, newPhone()).exitCode(),
                () -> create(slug, newPhone()).exitCode());
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            int failed = 0;
            for (Future<Integer> done : pool.invokeAll(both)) {
                failed += done.get();
            }
            assertThat(failed).isEqualTo(1);
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE company_id = ?", Long.class, companyId()))
                .isEqualTo(1);
    }

    @Test
    void suspendingWarnsFirstAndDeletesNothing() throws Exception {
        Long id = data.newCompany();
        slug = data.slugOf(id);
        Offering doorToDoor = data.fixedPriceOffering(id);
        data.rate(id, doorToDoor, "15000.00", LocalDate.now(clock).minusDays(1));
        Long slotId = data.slot(id, doorToDoor, LocalDate.now(clock).plusDays(7), 4).getId();
        PublicClient.of(mvc, slug).send("/bookings", """
                {"slotId":%d,"seats":1,"originAddress":"Mitre 100, Rojas",
                 "destinationAddress":"Obelisco, Capital",%s}"""
                .formatted(slotId, PublicClient.customer(newPhone()))).andExpect(status().isCreated());
        AuthenticatedUser admin = data.admin(id);

        Result warned = run("--comando=suspender-empresa", "--direccion=" + slug);
        assertThat(warned.exitCode()).isEqualTo(1);
        assertThat(warned.text()).contains("Reservas por delante: 1.").contains("--confirmar");
        mvc.perform(get("/api/v1/public/companies/" + slug)).andExpect(status().isOk());

        assertThat(run("--comando=suspender-empresa", "--direccion=" + slug, "--confirmar").exitCode()).isZero();
        mvc.perform(get("/api/v1/public/companies/" + slug)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/admin/offerings").with(as(admin))).andExpect(status().isUnauthorized());

        // Its unpaid bookings still expire, so nothing is held forever.
        jdbc.update("UPDATE booking SET payment_due_at = now() - interval '1 hour' WHERE company_id = ?", id);
        expiryJob.run();
        assertThat(jdbc.queryForObject("SELECT status FROM booking WHERE company_id = ?", String.class, id))
                .isEqualTo("EXPIRED");

        assertThat(run("--comando=reactivar-empresa", "--direccion=" + slug).exitCode()).isZero();
        mvc.perform(get("/api/v1/public/companies/" + slug)).andExpect(status().isOk());
        assertThat(run("--comando=reactivar-empresa", "--direccion=" + slug).text()).contains("ya está activa");
    }

    @Test
    void aNewAccessIsOnlyForAnAdministratorOfThatCompany() {
        String phone = newPhone();
        create(slug, phone);

        assertThat(run("--comando=nuevo-acceso", "--direccion=" + slug, "--telefono=" + phone).text())
                .contains("#clave=");
        assertThat(run("--comando=nuevo-acceso", "--direccion=" + slug, "--telefono=" + newPhone()).exitCode())
                .isEqualTo(1);
        jdbc.update("UPDATE users SET role = 'OPERATOR' WHERE company_id = ?", companyId());
        assertThat(run("--comando=nuevo-acceso", "--direccion=" + slug, "--telefono=" + phone).exitCode())
                .isEqualTo(1);
    }

    @Test
    void thePlatformDecidesWhoMayCollectOnline() {
        create(slug, newPhone());
        assertThat(mayCollectOnline()).isFalse();

        assertThat(run("--comando=permitir-pago-online", "--direccion=" + slug).exitCode()).isZero();
        assertThat(mayCollectOnline()).isTrue();

        assertThat(run("--comando=bloquear-pago-online", "--direccion=" + slug).exitCode()).isZero();
        assertThat(mayCollectOnline()).isFalse();
        assertThat(run("--comando=permitir-pago-online", "--direccion=no-existe").exitCode()).isEqualTo(1);
    }

    private Boolean mayCollectOnline() {
        return jdbc.queryForObject("SELECT online_payments_allowed FROM company WHERE slug = ?", Boolean.class, slug);
    }

    @Test
    void anUnknownCommandExplainsTheOnesThereAre() {
        Result result = run("--comando=borrar-empresa", "--direccion=" + slug);

        assertThat(result.exitCode()).isEqualTo(1);
        assertThat(result.text()).contains("crear-empresa").contains("suspender-empresa");
    }

    private Result create(String address, String phone) {
        return run("--comando=crear-empresa", "--direccion=" + address, "--nombre=Viajes del Sur",
                "--administrador=Ana Pérez", "--telefono=" + phone);
    }

    private Result run(String... args) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int exitCode = commands.run(new DefaultApplicationArguments(args),
                new PrintStream(out, true, StandardCharsets.UTF_8));
        return new Result(exitCode, out.toString(StandardCharsets.UTF_8));
    }

    private Long companyId() {
        return jdbc.queryForObject("SELECT id FROM company WHERE slug = ?", Long.class, slug);
    }

    private long companies() {
        return jdbc.queryForObject("SELECT count(*) FROM company", Long.class);
    }

    private record Result(int exitCode, String text) {
    }
}
