package com.reservas.api.core.company.domain;

import com.reservas.api.common.persistence.TenantEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** Booking rules of a company. The ones that depend on the service are in the service (see Offering). */
@Entity
@Table(name = "company_settings")
public class CompanySettings extends TenantEntity {

    @Column(name = "daily_booking_limit", nullable = false)
    private int dailyBookingLimit;

    @Column(name = "payment_minutes", nullable = false)
    private int paymentMinutes;

    @Column(name = "manual_payment_hours", nullable = false)
    private int manualPaymentHours;

    @Column(name = "cancellation_notice_hours", nullable = false)
    private int cancellationNoticeHours;

    /** What a company starts with. */
    public CompanySettings() {
        change(new BookingRules(4, 30, 24, 0));
    }

    /** Only new bookings follow the new rules. */
    public void change(BookingRules rules) {
        this.dailyBookingLimit = rules.dailyBookingLimit();
        this.paymentMinutes = rules.paymentMinutes();
        this.manualPaymentHours = rules.manualPaymentHours();
        this.cancellationNoticeHours = rules.cancellationNoticeHours();
    }

    public BookingRules rules() {
        return new BookingRules(dailyBookingLimit, paymentMinutes, manualPaymentHours, cancellationNoticeHours);
    }

    /**
     * @param dailyBookingLimit       bookings in a day, per phone and per network
     * @param paymentMinutes          how long a booking made on the web holds its place unpaid
     * @param manualPaymentHours      the same, for one the company makes
     * @param cancellationNoticeHours how long before the departure a customer can no longer cancel a confirmed booking
     *                                on their own; 0 = until it leaves
     */
    public record BookingRules(int dailyBookingLimit, int paymentMinutes, int manualPaymentHours,
                               int cancellationNoticeHours) {
    }
}
