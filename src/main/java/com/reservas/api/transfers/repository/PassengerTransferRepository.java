package com.reservas.api.transfers.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.transfers.domain.PassengerTransfer;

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
}
