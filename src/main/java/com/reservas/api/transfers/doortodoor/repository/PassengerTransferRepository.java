package com.reservas.api.transfers.doortodoor.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.payment.domain.PaymentStatus;
import com.reservas.api.transfers.doortodoor.domain.BookedDay;
import com.reservas.api.transfers.doortodoor.domain.PassengerTransfer;

public interface PassengerTransferRepository extends JpaRepository<PassengerTransfer, Long> {

    List<PassengerTransfer> findByBookingIdIn(Collection<Long> bookingIds);

    Optional<PassengerTransfer> findByBookingId(Long bookingId);

    /**
     * Door-to-door bookings of one day (current company), by departure time. A null status means any status.
     * One query: booking, slot and offering come fetched (no N+1).
     */
    @Query("""
            select t from PassengerTransfer t
            join fetch t.booking b
            join fetch b.slot s
            join fetch s.offering
            where s.date = :date and (:status is null or b.status = :status)
            order by s.departureTime, s.id, b.id""")
    List<PassengerTransfer> findDayBookings(@Param("date") LocalDate date, @Param("status") BookingStatus status);

    /** Days with door-to-door bookings in those statuses (current company), and how many each one has. */
    @Query("""
            select new com.reservas.api.transfers.doortodoor.domain.BookedDay(s.date, count(t))
            from PassengerTransfer t
            join t.booking b
            join b.slot s
            where s.date between :from and :to and b.status in :statuses
            group by s.date
            order by s.date""")
    List<BookedDay> countBookingsByDay(@Param("from") LocalDate from, @Param("to") LocalDate to,
                                       @Param("statuses") Collection<BookingStatus> statuses);

    /** Every day with door-to-door bookings in that status (current company), the nearest first. */
    @Query("""
            select new com.reservas.api.transfers.doortodoor.domain.BookedDay(s.date, count(t))
            from PassengerTransfer t
            join t.booking b
            join b.slot s
            where b.status = :status
            group by s.date
            order by s.date""")
    List<BookedDay> countBookingsByDay(@Param("status") BookingStatus status);

    /** Every day with door-to-door bookings whose payment is in that status (current company), the nearest first. */
    @Query("""
            select new com.reservas.api.transfers.doortodoor.domain.BookedDay(s.date, count(t))
            from Payment p
            join p.booking b
            join PassengerTransfer t on t.booking = b
            join b.slot s
            where p.status = :status
            group by s.date
            order by s.date""")
    List<BookedDay> countPaymentsByDay(@Param("status") PaymentStatus status);

    /** Every day with cancelled door-to-door bookings that were paid through that provider and not refunded, unless the service is disabled. */
    @Query("""
            select new com.reservas.api.transfers.doortodoor.domain.BookedDay(s.date, count(t))
            from Payment p
            join p.booking b
            join PassengerTransfer t on t.booking = b
            join b.slot s
            where p.status = PaymentStatus.APPROVED and p.provider = :provider and b.status = BookingStatus.CANCELLED
              and b.offering.status <> OfferingStatus.DISABLED
            group by s.date
            order by s.date""")
    List<BookedDay> countCancelledAndPaidByDay(@Param("provider") String provider);
}
