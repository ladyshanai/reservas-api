package com.reservas.api.core.bookingaccess.repository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.bookingaccess.domain.BookingAccess;

public interface BookingAccessRepository extends JpaRepository<BookingAccess, Long> {

    boolean existsByKeyHash(String keyHash);

    boolean existsByBookingIdAndKeyHash(Long bookingId, String keyHash);

    boolean existsByBookingIdAndRetryHashAndCreatedAtAfter(Long bookingId, String retryHash, Instant since);

    long deleteByBookingId(Long bookingId);

    long deleteByBookingIdAndKeyHash(Long bookingId, String keyHash);

    /** Bookings the browser may manage whose trip is on the given day or later, the latest trips first. */
    @Query("select b from Booking b join fetch b.offering left join fetch b.slot where b.date >= :since"
            + " and b.id in (select a.bookingId from BookingAccess a where a.keyHash = :keyHash)"
            + " order by b.date desc, b.id desc")
    List<Booking> findBookingsOf(@Param("keyHash") String keyHash, @Param("since") LocalDate since);

    /** Accesses to bookings whose trip was before the given day. */
    @Query("select a from BookingAccess a join Booking b on b.id = a.bookingId where b.date < :day order by a.id")
    List<BookingAccess> findOfTripsBefore(@Param("day") LocalDate day);
}
