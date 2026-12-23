package com.reservas.api.core.booking.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.reservas.api.common.exception.RequestLimitExceededException;
import com.reservas.api.common.tenant.CurrentTenant;
import com.reservas.api.core.booking.domain.BookingCode;
import com.reservas.api.core.booking.domain.Customer;
import com.reservas.api.core.booking.repository.BookingRepository;

/**
 * Gate for every new booking: enforces the daily limit per phone and per IP and hands out a unique booking code. Cancelled bookings also count, so the limit cannot be dodged.
 * The phone count comes from the database; the IP count is kept in memory, so IPs are never stored.
 */
@Component
public class BookingIntake {

    /** Purge the IP counters of past days when the map grows this much. */
    private static final int MAX_TRACKED_IPS = 10_000;

    private final BookingRepository bookings;
    private final CurrentTenant tenant;
    private final Clock clock;
    private final int dailyLimit;
    private final Map<String, DailyCount> requestsByIp = new ConcurrentHashMap<>();

    public BookingIntake(BookingRepository bookings, CurrentTenant tenant, Clock clock,
                         @Value("${app.bookings.daily-limit}") int dailyLimit) {
        this.bookings = bookings;
        this.tenant = tenant;
        this.clock = clock;
        this.dailyLimit = dailyLimit;
    }

    /**
     * Checks the limits and returns the code for the new booking. Call it inside the transaction that saves
     * the booking: the IP request is counted only if that transaction commits.
     */
    public String admit(Customer customer, String clientIp) {
        LocalDate today = LocalDate.now(clock);
        String ipKey = tenant.companyId().orElseThrow() + "|" + clientIp;
        if (requestsToday(ipKey, today) >= dailyLimit || isPhoneAtLimit(customer, today)) {
            throw new RequestLimitExceededException(
                    "Llegaste al límite de " + dailyLimit + " reservas por día. Probá de nuevo mañana.");
        }
        countAfterCommit(ipKey, today);
        return newCode();
    }

    /**
     * Same as {@link #admit}, for a booking the company makes for a customer. The limit per phone still holds;
     * the one per IP does not, because all of these come from the company's own connection.
     */
    public String admitManual(Customer customer) {
        if (isPhoneAtLimit(customer, LocalDate.now(clock))) {
            throw new RequestLimitExceededException(
                    "Ese teléfono ya llegó al límite de " + dailyLimit + " reservas por día.");
        }
        return newCode();
    }

    private boolean isPhoneAtLimit(Customer customer, LocalDate today) {
        Instant startOfDay = today.atStartOfDay(clock.getZone()).toInstant();
        return bookings.countByCustomerPhoneAndCreatedAtGreaterThanEqual(customer.getPhone(), startOfDay)
                >= dailyLimit;
    }

    private String newCode() {
        String code;
        do {
            code = BookingCode.random();
        } while (bookings.existsByCode(code));
        return code;
    }

    private int requestsToday(String ipKey, LocalDate today) {
        DailyCount count = requestsByIp.get(ipKey);
        return count != null && count.day().equals(today) ? count.requests() : 0;
    }

    private void countAfterCommit(String ipKey, LocalDate today) {
        Runnable count = () -> {
            if (requestsByIp.size() > MAX_TRACKED_IPS) {
                requestsByIp.values().removeIf(entry -> !entry.day().equals(today));
            }
            requestsByIp.merge(ipKey, new DailyCount(today, 1), (previous, one) ->
                    previous.day().equals(today) ? new DailyCount(today, previous.requests() + 1) : one);
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    count.run();
                }
            });
        } else {
            count.run();
        }
    }

    private record DailyCount(LocalDate day, int requests) {
    }
}
