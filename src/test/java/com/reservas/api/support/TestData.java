package com.reservas.api.support;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

import org.springframework.boot.test.context.TestComponent;
import org.springframework.jdbc.core.JdbcTemplate;

import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.common.tenant.TenantContext;
import com.reservas.api.core.company.domain.Company;
import com.reservas.api.core.company.repository.CompanyRepository;
import com.reservas.api.core.offering.domain.BusinessModule;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.offering.domain.PricingMode;
import com.reservas.api.core.offering.repository.OfferingRepository;
import com.reservas.api.core.rate.domain.Rate;
import com.reservas.api.core.rate.repository.RateRepository;
import com.reservas.api.core.route.domain.Route.RouteDetails;
import com.reservas.api.core.route.domain.Route;
import com.reservas.api.core.route.repository.RouteRepository;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.core.slot.repository.SlotRepository;
import com.reservas.api.core.user.domain.Role;
import com.reservas.api.core.user.domain.User;
import com.reservas.api.core.user.repository.UserRepository;

/** Builds isolated test data: each call creates its own company, so tests never interfere. */
@TestComponent
public class TestData {

    /** Price per trip of {@link #exclusiveOffering(Long)}. */
    public static final String EXCLUSIVE_PRICE = "90000.00";

    /** Route of {@link #slot(Long, Offering, LocalDate, int)}. */
    public static final String ROUTE = "Rojas a Capital";

    private final TenantContext tenantContext;
    private final CompanyRepository companies;
    private final OfferingRepository offerings;
    private final UserRepository users;
    private final SlotRepository slots;
    private final RateRepository rates;
    private final RouteRepository routes;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    public TestData(TenantContext tenantContext, CompanyRepository companies, OfferingRepository offerings,
                    UserRepository users, SlotRepository slots, RateRepository rates, RouteRepository routes,
                    JdbcTemplate jdbc, Clock clock) {
        this.tenantContext = tenantContext;
        this.companies = companies;
        this.offerings = offerings;
        this.users = users;
        this.slots = slots;
        this.rates = rates;
        this.routes = routes;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public Long newCompany() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Long id = companies.save(new Company("test-" + suffix, "Test company " + suffix)).getId();
        allowOnlinePayments(id, true);
        return id;
    }

    /** The platform lets the company collect online. A real new one starts without it. */
    public void allowOnlinePayments(Long companyId, boolean allowed) {
        jdbc.update("UPDATE company SET online_payments_allowed = ? WHERE id = ?", allowed, companyId);
    }

    public Offering fixedPriceOffering(Long companyId) {
        return tenantContext.runAs(companyId, () -> offerings.save(
                new Offering("DOOR_TO_DOOR", "Puerta a puerta", BusinessModule.TRANSFERS, PricingMode.FIXED)));
    }

    /** Quoted parcel offering with departures of its own. */
    public Offering parcelOffering(Long companyId) {
        return tenantContext.runAs(companyId, () -> offerings.save(
                new Offering("PARCEL", "Paquetería", BusinessModule.TRANSFERS, PricingMode.QUOTED)));
    }

    /** Quoted parcel offering that travels on the given door-to-door offering (as in V2). */
    public Offering parcelOffering(Long companyId, Offering doorToDoor) {
        Offering parcel = parcelOffering(companyId);
        jdbc.update("UPDATE offering SET base_offering_id = ? WHERE id = ?", doorToDoor.getId(), parcel.getId());
        return parcel;
    }

    /**
     * Fixed-price exclusive offering (90000 per trip since a month ago) enabled on Tuesday, Thursday,
     * Saturday and Sunday for up to 4 passengers.
     */
    public Offering exclusiveOffering(Long companyId) {
        Offering exclusive = tenantContext.runAs(companyId, () -> offerings.save(
                new Offering("EXCLUSIVE", "Viaje exclusivo", BusinessModule.TRANSFERS, PricingMode.FIXED)));
        rate(companyId, exclusive, EXCLUSIVE_PRICE, LocalDate.now(clock).minusDays(30));
        for (int day : new int[] {2, 4, 6, 7}) {
            jdbc.update("INSERT INTO offering_schedule (company_id, offering_id, day_of_week, capacity)"
                    + " VALUES (?, ?, ?, 4)", companyId, exclusive.getId(), day);
        }
        return exclusive;
    }

    public void blockDay(Long companyId, LocalDate date) {
        jdbc.update("INSERT INTO blocked_period (company_id, start_date, end_date, reason) VALUES (?, ?, ?, 'Test')",
                companyId, date, date);
    }

    /** Blocks the day for one service only. */
    public void blockDay(Long companyId, Long offeringId, LocalDate date) {
        jdbc.update("""
                INSERT INTO blocked_period (company_id, offering_id, start_date, end_date, reason)
                VALUES (?, ?, ?, ?, 'Test')""", companyId, offeringId, date, date);
    }

    public AuthenticatedUser admin(Long companyId) {
        return user(companyId, Role.ADMIN);
    }

    public AuthenticatedUser operator(Long companyId) {
        return user(companyId, Role.OPERATOR);
    }

    private AuthenticatedUser user(Long companyId, Role role) {
        String phone = "11" + String.format("%08d", (int) (Math.random() * 100_000_000));
        User user = tenantContext.runAs(companyId, () -> users.save(
                new User("Test user", phone, null, "test-hash", role)));
        return new AuthenticatedUser(user.getId(), companyId, user.getName(), role.name());
    }

    public String slugOf(Long companyId) {
        return jdbc.queryForObject("SELECT slug FROM company WHERE id = ?", String.class, companyId);
    }

    /** Internal ids never reach the customers, so the tests read them from the database. */
    public Long bookingId(Long companyId, String code) {
        return jdbc.queryForObject("SELECT id FROM booking WHERE company_id = ? AND code = ?", Long.class,
                companyId, code);
    }

    public Long parcelId(Long companyId, String code) {
        return jdbc.queryForObject("SELECT id FROM parcel WHERE booking_id = ?", Long.class,
                bookingId(companyId, code));
    }

    public Long exclusiveTripId(Long companyId, String code) {
        return jdbc.queryForObject("SELECT id FROM exclusive_trip WHERE booking_id = ?", Long.class,
                bookingId(companyId, code));
    }

    public Slot slot(Long companyId, Offering offering, LocalDate date, int capacity) {
        return slot(companyId, offering, date, LocalTime.of(3, 0), capacity);
    }

    public Slot slot(Long companyId, Offering offering, LocalDate date, LocalTime time, int capacity) {
        return tenantContext.runAs(companyId, () -> slots.save(
                new Slot(offering, date, time, routeOf(ROUTE), capacity)));
    }

    /** Price of a single route; the others keep the general one. */
    public void routeRate(Long companyId, Offering offering, Long routeId, String variant, String amount,
                          LocalDate validFrom) {
        tenantContext.runAs(companyId, () -> rates.save(new Rate(offering, variant,
                routes.findById(routeId).orElseThrow(), new BigDecimal(amount), validFrom)));
    }

    /** Id of the company's route with that name, created the first time. */
    public Long route(Long companyId, String name) {
        return tenantContext.runAs(companyId, () -> routeOf(name).getId());
    }

    /** Offered in the trips with an agreed time. */
    public Long tripRoute(Long companyId, String name) {
        return tenantContext.runAs(companyId, () -> routes.save(
                new Route(new RouteDetails(name, "Rojas", "Capital", true))).getId());
    }

    private Route routeOf(String name) {
        return routes.findFirstByNameIgnoreCase(name).orElseGet(() -> routes.save(
                new Route(new RouteDetails(name, "Rojas", "Capital", false))));
    }

    public void rate(Long companyId, Offering offering, String amount, LocalDate validFrom) {
        rate(companyId, offering, Rate.STANDARD, amount, validFrom);
    }

    public void rate(Long companyId, Offering offering, String variant, String amount, LocalDate validFrom) {
        tenantContext.runAs(companyId, () -> rates.save(
                new Rate(offering, variant, null, new BigDecimal(amount), validFrom)));
    }
}
