package com.reservas.api.core.booking;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.tenant.TenantContext;
import com.reservas.api.core.booking.domain.ContactChannel;
import com.reservas.api.core.booking.domain.Customer;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.core.slot.repository.SlotRepository;
import com.reservas.api.support.PublicClient;
import com.reservas.api.support.TestData;
import com.reservas.api.transfers.doortodoor.service.DoorToDoorBookingService;
import com.reservas.api.transfers.doortodoor.service.DoorToDoorBookingService.DoorToDoorBooking;
import com.reservas.api.transfers.shared.service.NewBooking;

/** Six customers try to book a 4-seat slot at the same time: exactly four must succeed. */
@SpringBootTest
@Import({TestcontainersConfiguration.class, TestData.class})
class ConcurrentBookingTest {

    private static final int CAPACITY = 4;
    private static final int CUSTOMERS = 6;

    private final TestData data;
    private final TenantContext tenantContext;
    private final DoorToDoorBookingService bookingService;
    private final SlotRepository slots;
    private final Clock clock;

    ConcurrentBookingTest(TestData data,
                          TenantContext tenantContext,
                          DoorToDoorBookingService bookingService,
                          SlotRepository slots,
                          Clock clock) {
        this.data = data;
        this.tenantContext = tenantContext;
        this.bookingService = bookingService;
        this.slots = slots;
        this.clock = clock;
    }

    @Test
    void neverSellsMoreSeatsThanTheSlotHas() throws Exception {
        Long companyId = data.newCompany();
        Offering offering = data.fixedPriceOffering(companyId);
        Slot slot = data.slot(companyId, offering, LocalDate.now(clock).plusDays(7), CAPACITY);
        data.rate(companyId, offering, "15000.00", LocalDate.now(clock));
        List<NewBooking> customers = new ArrayList<>();
        for (int i = 0; i < CUSTOMERS; i++) {
            customers.add(new NewBooking(new Customer("Cliente " + i, PublicClient.newPhone(), null), "10.1.0." + i,
                    ContactChannel.WHATSAPP, null));
        }

        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(CUSTOMERS);
        List<Future<Boolean>> results = new ArrayList<>();
        for (NewBooking customer : customers) {
            results.add(pool.submit(() -> {
                start.await();
                try {
                    tenantContext.runAs(companyId, () -> bookingService.book(customer,
                            new DoorToDoorBooking(slot.getId(), 1, "Origen 123", "Destino 456", null), null));
                    return true;
                } catch (BusinessRuleException e) {
                    return false;
                }
            }));
        }
        start.countDown();

        int succeeded = 0;
        for (Future<Boolean> result : results) {
            if (result.get()) {
                succeeded++;
            }
        }
        pool.shutdown();

        assertThat(succeeded).isEqualTo(CAPACITY);
        int booked = tenantContext.runAs(companyId, () -> slots.findById(slot.getId()).orElseThrow().getBookedSeats());
        assertThat(booked).isEqualTo(CAPACITY);
    }
}
