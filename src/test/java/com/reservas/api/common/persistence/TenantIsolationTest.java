package com.reservas.api.common.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;
import java.util.function.Supplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.common.tenant.TenantContext;
import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.BookingCode;
import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.core.booking.domain.Customer;
import com.reservas.api.core.booking.repository.BookingRepository;
import com.reservas.api.core.company.domain.Company;
import com.reservas.api.core.company.repository.CompanyRepository;
import com.reservas.api.core.offering.domain.BusinessModule;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.offering.domain.PricingMode;
import com.reservas.api.core.offering.repository.OfferingRepository;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.core.slot.repository.SlotRepository;
import com.reservas.api.core.user.domain.Role;
import com.reservas.api.core.user.domain.User;
import com.reservas.api.core.user.repository.UserRepository;
import com.reservas.api.transfers.domain.ExclusiveTrip;
import com.reservas.api.transfers.domain.ExclusiveTrip.TripDetails;
import com.reservas.api.transfers.domain.Parcel;
import com.reservas.api.transfers.domain.Parcel.ParcelDetails;
import com.reservas.api.transfers.domain.ParcelSize;
import com.reservas.api.transfers.domain.ParcelType;
import com.reservas.api.transfers.domain.PassengerTransfer;
import com.reservas.api.transfers.domain.TripDirection;
import com.reservas.api.transfers.repository.ExclusiveTripRepository;
import com.reservas.api.transfers.repository.ParcelRepository;
import com.reservas.api.transfers.repository.PassengerTransferRepository;

/**
 * Guarantees that a company cannot see, modify or delete data of another one.
 * PROJECT RULE: this test is never deleted or disabled. If it fails, isolation is broken.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class TenantIsolationTest {

    /** Same phone in both companies: valid, because uniqueness is per company. */
    private static final String PHONE = "1100000000";
    private static final Customer CUSTOMER = new Customer("Ana Pérez", PHONE, null);

    private final TenantContext tenantContext;
    private final CompanyRepository companies;
    private final OfferingRepository offerings;
    private final UserRepository users;
    private final SlotRepository slots;
    private final BookingRepository bookings;
    private final PassengerTransferRepository transfers;
    private final ParcelRepository parcels;
    private final ExclusiveTripRepository exclusiveTrips;

    TenantIsolationTest(TenantContext tenantContext,
                        CompanyRepository companies,
                        OfferingRepository offerings,
                        UserRepository users,
                        SlotRepository slots,
                        BookingRepository bookings,
                        PassengerTransferRepository transfers,
                        ParcelRepository parcels,
                        ExclusiveTripRepository exclusiveTrips) {
        this.tenantContext = tenantContext;
        this.companies = companies;
        this.offerings = offerings;
        this.users = users;
        this.slots = slots;
        this.bookings = bookings;
        this.transfers = transfers;
        this.parcels = parcels;
        this.exclusiveTrips = exclusiveTrips;
    }

    private CompanyData a;
    private CompanyData b;

    @BeforeEach
    void createTwoCompanies() {
        a = createCompanyWithData();
        b = createCompanyWithData();
    }

    @AfterEach
    void clearContext() {
        tenantContext.clear();
    }

    @Test
    void listingOnlyReturnsDataOfTheCurrentCompany() {
        asA(() -> {
            assertThat(bookings.findAll()).extracting(Booking::getId).containsExactly(a.booking().getId());
            assertThat(users.findAll()).extracting(User::getId).containsExactly(a.user().getId());
            assertThat(slots.findAll()).extracting(Slot::getId)
                    .containsExactlyInAnyOrder(a.slot().getId(), a.freeSlot().getId());
            return null;
        });
    }

    @Test
    void findingByIdOfAnotherCompanyReturnsEmpty() {
        asA(() -> {
            assertThat(bookings.findById(b.booking().getId())).isEmpty();
            assertThat(slots.findById(b.slot().getId())).isEmpty();
            assertThat(offerings.findById(b.offering().getId())).isEmpty();
            return null;
        });
    }

    @Test
    void findingByUniqueFieldOnlyFindsTheCurrentCompanyRow() {
        User found = asA(() -> users.findByPhone(PHONE).orElseThrow());

        assertThat(found.getId()).isEqualTo(a.user().getId());
        assertThat(found.getCompanyId()).isEqualTo(a.companyId());
    }

    @Test
    void aBookingOfAnotherCompanyCannotBeModified() {
        Booking bookingOfB = b.booking();
        bookingOfB.cancel();

        // For A the row of B does not exist: Hibernate rejects the update.
        assertThatThrownBy(() -> asA(() -> bookings.save(bookingOfB)))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);

        Booking reloaded = asB(() -> bookings.findById(bookingOfB.getId()).orElseThrow());
        assertThat(reloaded.getStatus()).isEqualTo(BookingStatus.PENDING_PAYMENT);
    }

    @Test
    void aSlotOfAnotherCompanyCannotBeDeleted() {
        Long slotOfB = b.freeSlot().getId();

        asA(() -> {
            slots.deleteById(slotOfB);
            return null;
        });

        assertThat(asB(() -> slots.existsById(slotOfB))).isTrue();
    }

    @Test
    void theDatabaseRejectsABookingPointingToASlotOfAnotherCompany() {
        Booking crossed = Booking.awaitingPayment(BookingCode.random(), CUSTOMER, a.offering(), b.slot(), 1, BigDecimal.TEN,
                Instant.now().plusSeconds(1800));

        // The foreign key (company_id, slot_id) does not exist for A.
        assertThatThrownBy(() -> asA(() -> bookings.save(crossed)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void theDatabaseRejectsTransferDataPointingToABookingOfAnotherCompany() {
        PassengerTransfer crossed = new PassengerTransfer(b.booking(), "Origen", "Destino", null);

        assertThatThrownBy(() -> asA(() -> transfers.save(crossed)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void theDatabaseRejectsAParcelPointingToABookingOfAnotherCompany() {
        Parcel crossed = new Parcel(b.booking(), new ParcelDetails(ParcelType.SHIPMENT, "Origen", "Destino",
                "Caja", ParcelSize.SMALL, false, null, "Ana", "2475408616", "Luis", "1155550000"));

        assertThatThrownBy(() -> asA(() -> parcels.save(crossed)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void theDatabaseRejectsAnExclusiveTripPointingToABookingOfAnotherCompany() {
        ExclusiveTrip crossed = new ExclusiveTrip(b.booking(), new TripDetails(LocalDate.now(), LocalTime.NOON,
                TripDirection.OUTBOUND, "Origen", "Destino", 1, null));

        assertThatThrownBy(() -> asA(() -> exclusiveTrips.save(crossed)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void countingOnlyCountsDataOfTheCurrentCompany() {
        asA(() -> {
            assertThat(bookings.count()).isEqualTo(1);
            assertThat(users.count()).isEqualTo(1);
            assertThat(offerings.count()).isEqualTo(1);
            assertThat(slots.count()).isEqualTo(2);
            return null;
        });
    }

    // ------------------------------------------------------------------ helpers

    private <T> T asA(Supplier<T> action) {
        return tenantContext.runAs(a.companyId(), action);
    }

    private <T> T asB(Supplier<T> action) {
        return tenantContext.runAs(b.companyId(), action);
    }

    private CompanyData createCompanyWithData() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Company company = companies.save(new Company("test-" + suffix, "Test company " + suffix));

        return tenantContext.runAs(company.getId(), () -> {
            Offering offering = offerings.save(
                    new Offering("TRANSFER", "Traslado", BusinessModule.TRANSFERS, PricingMode.FIXED));
            User user = users.save(new User("Admin " + suffix, PHONE, null, "test-hash", Role.ADMIN));
            LocalDate date = LocalDate.now().plusDays(7);
            Slot slot = slots.save(new Slot(offering, date, LocalTime.of(3, 0), "Ida", 4));
            Slot freeSlot = slots.save(new Slot(offering, date, LocalTime.of(16, 0), "Vuelta", 4));
            Booking booking = bookings.save(
                    Booking.awaitingPayment(BookingCode.random(), CUSTOMER, offering, slot, 1, new BigDecimal("15000.00"),
                            Instant.now().plusSeconds(1800)));
            return new CompanyData(company.getId(), offering, user, slot, freeSlot, booking);
        });
    }

    private record CompanyData(Long companyId, Offering offering, User user,
                               Slot slot, Slot freeSlot, Booking booking) {
    }
}
