package com.reservas.api.support;

import java.math.BigDecimal;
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
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.core.slot.repository.SlotRepository;
import com.reservas.api.core.user.domain.Role;
import com.reservas.api.core.user.domain.User;
import com.reservas.api.core.user.repository.UserRepository;

/** Builds isolated test data: each call creates its own company, so tests never interfere. */
@TestComponent
public class TestData {

    private final TenantContext tenantContext;
    private final CompanyRepository companies;
    private final OfferingRepository offerings;
    private final UserRepository users;
    private final SlotRepository slots;
    private final RateRepository rates;
    private final JdbcTemplate jdbc;

    public TestData(TenantContext tenantContext, CompanyRepository companies, OfferingRepository offerings,
                    UserRepository users, SlotRepository slots, RateRepository rates,
                    JdbcTemplate jdbc) {
        this.tenantContext = tenantContext;
        this.companies = companies;
        this.offerings = offerings;
        this.users = users;
        this.slots = slots;
        this.rates = rates;
        this.jdbc = jdbc;
    }

    public Long newCompany() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        return companies.save(new Company("test-" + suffix, "Test company " + suffix)).getId();
    }

    public Offering fixedPriceOffering(Long companyId) {
        return tenantContext.runAs(companyId, () -> offerings.save(
                new Offering("DOOR_TO_DOOR", "Puerta a puerta", BusinessModule.TRANSFERS, PricingMode.FIXED)));
    }

    /** Quoted parcel offering that travels on the given door-to-door offering (as in V2). */
    public Offering parcelOffering(Long companyId, Offering doorToDoor) {
        Offering parcel = tenantContext.runAs(companyId, () -> offerings.save(
                new Offering("PARCEL", "Paquetería", BusinessModule.TRANSFERS, PricingMode.QUOTED)));
        jdbc.update("UPDATE offering SET base_offering_id = ? WHERE id = ?", doorToDoor.getId(), parcel.getId());
        return parcel;
    }

    /** On-request exclusive offering enabled on Tuesday, Thursday, Saturday and Sunday for up to 4 passengers. */
    public Offering exclusiveOffering(Long companyId) {
        Offering exclusive = tenantContext.runAs(companyId, () -> offerings.save(
                new Offering("EXCLUSIVE", "Viaje exclusivo", BusinessModule.TRANSFERS, PricingMode.QUOTED)));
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

    public AuthenticatedUser customer(Long companyId) {
        return user(companyId, Role.CUSTOMER);
    }

    public AuthenticatedUser admin(Long companyId) {
        return user(companyId, Role.ADMIN);
    }

    public Slot slot(Long companyId, Offering offering, LocalDate date, int capacity) {
        return tenantContext.runAs(companyId, () -> slots.save(
                new Slot(offering, date, LocalTime.of(3, 0), "Rojas a Capital", capacity)));
    }

    public void rate(Long companyId, Offering offering, String amount, LocalDate validFrom) {
        tenantContext.runAs(companyId, () -> rates.save(new Rate(offering, new BigDecimal(amount), validFrom)));
    }

    private AuthenticatedUser user(Long companyId, Role role) {
        String phone = "11" + String.format("%08d", (int) (Math.random() * 100_000_000));
        User user = tenantContext.runAs(companyId, () -> users.save(
                new User("Test " + role, phone, null, "test-hash", role)));
        return new AuthenticatedUser(user.getId(), companyId, user.getName(), role.name());
    }
}
