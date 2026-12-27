package com.reservas.api.platform;

import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;
import java.util.function.Supplier;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

import com.reservas.api.common.domain.PhoneNumber;
import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.exception.ConflictException;
import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.common.phone.PhoneFormat;
import com.reservas.api.common.tenant.TenantContext;
import com.reservas.api.common.web.CompanyAddress;
import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.core.booking.repository.BookingRepository;
import com.reservas.api.core.company.domain.Company;
import com.reservas.api.core.company.domain.CompanySettings;
import com.reservas.api.core.company.repository.CompanyRepository;
import com.reservas.api.core.company.repository.CompanySettingsRepository;
import com.reservas.api.core.offering.repository.OfferingRepository;
import com.reservas.api.core.offering.service.ServiceTemplates;
import com.reservas.api.core.slot.service.SlotGenerationService;
import com.reservas.api.core.user.domain.Role;
import com.reservas.api.core.user.domain.User;
import com.reservas.api.core.user.repository.UserRepository;
import com.reservas.api.core.user.service.AccountLinks;
import com.reservas.api.core.user.service.AccountLinks.IssuedLink;

/**
 * What whoever runs the platform does with the companies. No endpoint reaches it, only {@link PlatformCommands}.
 */
@Service
public class CompanyProvisioning {

    /** What Java puts in place of a letter it could not read. */
    private static final String UNREADABLE = "\uFFFD";

    private final CompanyRepository companies;
    private final CompanySettingsRepository settings;
    private final OfferingRepository offerings;
    private final UserRepository users;
    private final BookingRepository bookings;
    private final ServiceTemplates services;
    private final SlotGenerationService slotGeneration;
    private final AccountLinks links;
    private final CompanyAddress addresses;
    private final PhoneFormat phoneFormat;
    private final PasswordEncoder passwordEncoder;
    private final TenantContext tenantContext;
    private final TransactionOperations transaction;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    public CompanyProvisioning(CompanyRepository companies, CompanySettingsRepository settings,
                               OfferingRepository offerings, UserRepository users, BookingRepository bookings,
                               ServiceTemplates services, SlotGenerationService slotGeneration, AccountLinks links,
                               CompanyAddress addresses, PhoneFormat phoneFormat, PasswordEncoder passwordEncoder,
                               TenantContext tenantContext, TransactionOperations transaction, JdbcTemplate jdbc,
                               Clock clock) {
        this.companies = companies;
        this.settings = settings;
        this.offerings = offerings;
        this.users = users;
        this.bookings = bookings;
        this.services = services;
        this.slotGeneration = slotGeneration;
        this.links = links;
        this.addresses = addresses;
        this.phoneFormat = phoneFormat;
        this.passwordEncoder = passwordEncoder;
        this.tenantContext = tenantContext;
        this.transaction = transaction;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** The company with everything it needs to start, or nothing at all if any step fails. */
    public NewCompany create(String address, String name, String adminName, String adminPhone) {
        String slug = new CompanySlug(address).value();
        String companyName = required(name, "el nombre de la empresa");
        String contactName = required(adminName, "el nombre de quien la administra");
        String phone = validPhone(adminPhone);
        String nobodyKnows = passwordEncoder.encode(UUID.randomUUID().toString());

        // Hibernate takes the company when the transaction starts, so its id has to exist before the company does.
        Long id = jdbc.queryForObject("SELECT nextval(pg_get_serial_sequence('company', 'id'))", Long.class);
        IssuedLink link = as(id, () -> {
            insertCompany(id, slug, companyName);
            settings.save(new CompanySettings());
            services.newServices().forEach(service -> {
                service.startClosing();
                service.disable();
                offerings.save(service);
            });
            User admin = users.save(User.invited(contactName, phone, Role.ADMIN, nobodyKnows));
            return links.issue(admin, null);
        });
        return new NewCompany(addresses.webOf(slug), link);
    }

    private void insertCompany(Long id, String slug, String name) {
        int inserted = jdbc.update("""
                INSERT INTO company (id, slug, name) OVERRIDING SYSTEM VALUE VALUES (?, ?, ?)
                ON CONFLICT (slug) DO NOTHING""", id, slug, name);
        if (inserted == 0) {
            throw new ConflictException("Ya hay una empresa con la dirección «%s».".formatted(slug));
        }
    }

    /** Bookings that customers still expect to use. */
    public long upcomingBookings(String address) {
        Company company = find(address);
        return as(company.getId(), () -> bookings.countByStatusInAndDateGreaterThanEqual(BookingStatus.active(),
                LocalDate.now(clock)));
    }

    /** From the next request, its website and its panel stop answering. Nothing is deleted. */
    public void suspend(String address) {
        setActive(find(address), false);
    }

    public void reactivate(String address) {
        Company company = find(address);
        setActive(company, true);
        // The departures of the days it was suspended were not generated.
        tenantContext.runAs(company.getId(), slotGeneration::generateForCurrentCompany);
    }

    /** A brake of the platform: to collect online, the company also has to connect its account. */
    public void allowOnlinePayments(String address, boolean allowed) {
        Company company = find(address);
        if (company.isOnlinePaymentsAllowed() == allowed) {
            throw new BusinessRuleException(allowed ? "Esa empresa ya tiene permitido el pago online."
                    : "Esa empresa ya tiene bloqueado el pago online.");
        }
        company.setOnlinePaymentsAllowed(allowed);
        companies.save(company);
    }

    /** For an administrator who cannot get in and has nobody in the company to ask. */
    public IssuedLink newAccess(String address, String adminPhone) {
        Company company = find(address);
        String phone = PhoneNumber.normalize(adminPhone);
        return as(company.getId(), () -> links.issue(users.findByPhone(phone)
                .filter(user -> user.getRole() == Role.ADMIN && user.isActive())
                .orElseThrow(() -> new NotFoundException(
                        "Esa empresa no tiene una cuenta activa de administrador con ese teléfono.")), null));
    }

    private Company find(String address) {
        return companies.findBySlug(address == null ? "" : address)
                .orElseThrow(() -> new NotFoundException("No hay una empresa con la dirección «%s».".formatted(address)));
    }

    private void setActive(Company company, boolean active) {
        if (company.isActive() == active) {
            throw new BusinessRuleException(active ? "Esa empresa ya está activa." : "Esa empresa ya está suspendida.");
        }
        company.setActive(active);
        companies.save(company);
    }

    private <T> T as(Long companyId, Supplier<T> action) {
        return tenantContext.runAs(companyId, () -> transaction.execute(status -> action.get()));
    }

    private String validPhone(String phone) {
        return phoneFormat.require(required(phone, "el teléfono de quien la administra"));
    }

    private static String required(String value, String what) {
        if (value == null || value.isBlank()) {
            throw new BusinessRuleException("Falta " + what + ".");
        }
        if (value.strip().length() > 120) {
            throw new BusinessRuleException("Es muy largo " + what + ": hasta 120 caracteres.");
        }
        // It never changes back by itself: better to stop than to save "Ana P?rez".
        if (value.contains(UNREADABLE)) {
            throw new BusinessRuleException("La consola no entendió los acentos de " + what
                    + ". Configurala en UTF-8 (en Linux, LC_ALL=C.UTF-8) y repetí el comando.");
        }
        return value.strip();
    }

    public record NewCompany(String url, IssuedLink adminLink) {
    }
}
