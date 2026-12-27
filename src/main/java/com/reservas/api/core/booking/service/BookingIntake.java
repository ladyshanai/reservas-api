package com.reservas.api.core.booking.service;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import com.reservas.api.common.exception.RequestLimitExceededException;
import com.reservas.api.common.security.AttemptLimitConfig;
import com.reservas.api.common.security.DailyQuota;
import com.reservas.api.common.tenant.CurrentTenant;
import com.reservas.api.core.booking.domain.BookingCode;
import com.reservas.api.core.booking.domain.Customer;
import com.reservas.api.core.booking.repository.BookingRepository;
import com.reservas.api.core.company.service.CompanyBookingRules;

/**
 * Gate for every new booking: enforces the daily limit per phone and per network and hands out a unique
 * booking code. Cancelled bookings also count, so the limit cannot be dodged.
 * Both limits are a DailyQuota, which only stores a hash of the phone and the network.
 */
@Component
public class BookingIntake {

    private final BookingRepository bookings;
    private final DailyQuota networkQuota;
    private final DailyQuota phoneQuota;
    private final CurrentTenant tenant;
    private final CompanyBookingRules rules;

    public BookingIntake(BookingRepository bookings,
                         @Qualifier(AttemptLimitConfig.BOOKING_NETWORK) DailyQuota networkQuota,
                         @Qualifier(AttemptLimitConfig.BOOKING_PHONE) DailyQuota phoneQuota,
                         CurrentTenant tenant, CompanyBookingRules rules) {
        this.bookings = bookings;
        this.networkQuota = networkQuota;
        this.phoneQuota = phoneQuota;
        this.tenant = tenant;
        this.rules = rules;
    }

    /**
     * Checks the limits and returns the code for the new booking. Call it inside the transaction that saves
     * the booking: it counts only if that transaction commits.
     *
     * @param network where the request comes from (see ClientIp)
     */
    public String admit(Customer customer, String network) {
        int dailyLimit = rules.current().dailyBookingLimit();
        // Always the network first: two requests at once never wait for each other in a circle.
        if (!networkQuota.take(ofCompany(network), dailyLimit) || !takeFromPhone(customer, dailyLimit)) {
            throw new RequestLimitExceededException(
                    "Llegaste al límite de " + dailyLimit + " reservas por día. Probá de nuevo mañana.");
        }
        return newCode();
    }

    /**
     * Same as {@link #admit}, for a booking the company makes for a customer. The limit per phone still holds;
     * the one per network does not, because all of these come from the company's own connection.
     */
    public String admitManual(Customer customer) {
        int dailyLimit = rules.current().dailyBookingLimit();
        if (!takeFromPhone(customer, dailyLimit)) {
            throw new RequestLimitExceededException(
                    "Ese teléfono ya llegó al límite de " + dailyLimit + " reservas por día.");
        }
        return newCode();
    }

    private boolean takeFromPhone(Customer customer, int dailyLimit) {
        return phoneQuota.take(ofCompany(customer.getPhone()), dailyLimit);
    }

    private String ofCompany(String key) {
        return tenant.companyId().orElseThrow() + "|" + key;
    }

    private String newCode() {
        String code;
        do {
            code = BookingCode.random();
        } while (bookings.existsByCode(code));
        return code;
    }
}
