package com.reservas.api.payment.repository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.reservas.api.core.booking.repository.OfferingBookings;
import com.reservas.api.payment.domain.Payment;
import com.reservas.api.payment.domain.PaymentStatus;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findByBookingId(Long bookingId);

    @EntityGraph(attributePaths = "booking")
    Optional<Payment> findByExternalId(String externalId);

    long countByAccountIdAndStatus(String accountId, PaymentStatus status);

    /** Bookings whose checkout in that account can still be paid. */
    @Query("""
            select b.id from Payment p join p.booking b
            where p.accountId = :accountId and p.status = PaymentStatus.PENDING
              and (b.status = BookingStatus.PENDING_PAYMENT or b.paymentDueAt > :now)""")
    List<Long> findOpenCheckouts(@Param("accountId") String accountId, @Param("now") Instant now);

    @Query("select p.booking.id from Payment p where p.outcomeUnknown and p.accountId = :accountId")
    List<Long> findOutcomeUnknown(@Param("accountId") String accountId);

    /** Paid bookings the company may still have to give back: the trips ahead, and the cancelled ones. */
    @Query("""
            select count(p) from Payment p join p.booking b
            where p.accountId = :accountId and p.status = PaymentStatus.APPROVED
              and (b.status = BookingStatus.CANCELLED or b.status = BookingStatus.CONFIRMED and b.date >= :today)""")
    long countToAnswerFor(@Param("accountId") String accountId, @Param("today") LocalDate today);

    @EntityGraph(attributePaths = "booking")
    List<Payment> findByBookingIdIn(Collection<Long> bookingIds);

    /** Payments in that status, by the offering of their booking (current company). */
    @Query("""
            select new com.reservas.api.core.booking.repository.OfferingBookings(b.offering.id, count(p))
            from Payment p join p.booking b
            where p.status = :status
            group by b.offering.id""")
    List<OfferingBookings> countByOffering(@Param("status") PaymentStatus status);

    /** Cancelled bookings that were paid through that provider and not refunded, by their offering. */
    @Query("""
            select new com.reservas.api.core.booking.repository.OfferingBookings(b.offering.id, count(p))
            from Payment p join p.booking b
            where p.status = PaymentStatus.APPROVED and p.provider = :provider and b.status = BookingStatus.CANCELLED
            group by b.offering.id""")
    List<OfferingBookings> countCancelledAndPaidByOffering(@Param("provider") String provider);
}
