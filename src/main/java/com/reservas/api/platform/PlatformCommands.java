package com.reservas.api.platform;

import java.io.PrintStream;
import java.time.Clock;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.Banner;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;

import com.reservas.api.common.exception.BusinessException;
import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.core.user.service.AccountLinks.IssuedLink;
import com.reservas.api.platform.CompanyProvisioning.NewCompany;

/**
 * Console of whoever runs the platform: the same program, started with --comando=..., does one thing and ends.
 * It needs access to the server and to its configuration, and it opens nothing on the network.
 */
@Component
public class PlatformCommands {

    private static final String COMMAND = "comando";
    private static final String HELP = """
            Comandos:
              --comando=crear-empresa --direccion=viajes-del-sur --nombre="Viajes del Sur" \
            --administrador="Ana Pérez" --telefono=2475408616
              --comando=suspender-empresa --direccion=viajes-del-sur --confirmar
              --comando=reactivar-empresa --direccion=viajes-del-sur
              --comando=nuevo-acceso --direccion=viajes-del-sur --telefono=2475408616
              --comando=permitir-pago-online --direccion=viajes-del-sur
              --comando=bloquear-pago-online --direccion=viajes-del-sur""";
    /** A command neither serves the web, nor runs the scheduled jobs, nor fills the console with logs. */
    private static final List<String> ALONE = List.of("--server.port=0", "--server.address=127.0.0.1",
            "--app.slots.generation-cron=-", "--app.booking-access.cleanup-cron=-", "--app.attempt-limits.cleanup-cron=-",
            "--app.payments.expiry-cron=-", "--app.payments.account-renewal-cron=-",
            "--app.initial-admin.company-slug=", "--logging.level.root=ERROR");

    private final CompanyProvisioning companies;
    private final Clock clock;

    public PlatformCommands(CompanyProvisioning companies, Clock clock) {
        this.companies = companies;
        this.clock = clock;
    }

    public static boolean isRequested(String[] args) {
        return new DefaultApplicationArguments(args).containsOption(COMMAND);
    }

    /** Starts the program only for the command. Returns the exit code. */
    public static int runAlone(Class<?> application, String[] args) {
        // From the IDE or Maven, devtools would start it a second time in another thread. It only reads it from here.
        System.setProperty("spring.devtools.restart.enabled", "false");
        String[] all = Stream.concat(Arrays.stream(args), ALONE.stream()).toArray(String[]::new);
        try (ConfigurableApplicationContext context = new SpringApplicationBuilder(application)
                .bannerMode(Banner.Mode.OFF).run(all)) {
            return context.getBean(PlatformCommands.class).run(new DefaultApplicationArguments(args), System.out);
        }
    }

    int run(ApplicationArguments args, PrintStream out) {
        try {
            out.println(answer(args));
            return 0;
        } catch (BusinessException e) {
            out.println("No se hizo ningún cambio. " + e.getMessage());
            return 1;
        }
    }

    private String answer(ApplicationArguments args) {
        String address = value(args, "direccion");
        return switch (value(args, COMMAND)) {
            case "crear-empresa" -> created(companies.create(address, value(args, "nombre"),
                    value(args, "administrador"), value(args, "telefono")));
            case "suspender-empresa" -> suspend(address, args.containsOption("confirmar"));
            case "reactivar-empresa" -> {
                companies.reactivate(address);
                yield "La empresa volvió a estar activa.";
            }
            case "nuevo-acceso" -> "Nuevo acceso listo." + linkText(companies.newAccess(address, value(args, "telefono")));
            case "permitir-pago-online" -> {
                companies.allowOnlinePayments(address, true);
                yield "La empresa ya puede cobrar online. Falta que conecte su cuenta en Configuración > Pagos.";
            }
            case "bloquear-pago-online" -> {
                companies.allowOnlinePayments(address, false);
                yield "La empresa ya no puede cobrar online. Su cuenta sigue conectada, para devolver lo ya cobrado.";
            }
            case null, default -> throw new BusinessRuleException("No conozco ese comando.\n" + HELP);
        };
    }

    private String suspend(String address, boolean isConfirmed) {
        long upcoming = companies.upcomingBookings(address);
        String pending = "Reservas por delante: " + upcoming + ".";
        if (!isConfirmed) {
            throw new BusinessRuleException(pending + " Su web y su panel van a dejar de responder, sin borrar nada."
                    + " Para seguir, repetí el comando con --confirmar.");
        }
        companies.suspend(address);
        return "Empresa suspendida. " + pending;
    }

    private String created(NewCompany company) {
        return "Empresa creada: " + company.url() + "\nSus servicios empiezan deshabilitados."
                + linkText(company.adminLink());
    }

    private String linkText(IssuedLink link) {
        String until = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(clock.getZone())
                .format(link.expiresAt());
        return "\nEnlace para elegir la contraseña, de un solo uso y hasta el " + until + ":\n" + link.url();
    }

    private static String value(ApplicationArguments args, String option) {
        List<String> values = args.getOptionValues(option);
        return values == null || values.isEmpty() ? null : values.getFirst();
    }
}
