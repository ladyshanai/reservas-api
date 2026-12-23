package com.reservas.api.transfers.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.payment.domain.PaymentStatus;
import com.reservas.api.transfers.domain.ExclusiveTrip;

public interface ExclusiveTripRepository extends JpaRepository<ExclusiveTrip, Long> {

    @EntityGraph(attributePaths = {"booking", "booking.offering"})
    Optional<ExclusiveTrip> findByBookingId(Long bookingId);

    @EntityGraph(attributePaths = {"booking", "booking.offering"})
    List<ExclusiveTrip> findByBookingStatusOrderByBookingDateAscIdAsc(BookingStatus status);

    @EntityGraph(attributePaths = {"booking", "booking.offering"})
    List<ExclusiveTrip> findAllByOrderByBookingDateAscIdAsc();

    @EntityGraph(attributePaths = {"booking", "booking.offering"})
    Optional<ExclusiveTrip> findWithCustomerById(Long id);

    @EntityGraph(attributePaths = {"booking", "booking.offering"})
    List<ExclusiveTrip> findByBookingDateAndBookingStatusInOrderById(LocalDate date, Collection<BookingStatus> statuses);

    boolean existsByConfirmedDate(LocalDate date);

    @Query("select t.confirmedDate from ExclusiveTrip t where t.confirmedDate between :from and :to")
    List<LocalDate> findConfirmedDatesBetween(LocalDate from, LocalDate to);

    long countByBookingStatus(BookingStatus status);

    @Query("select count(t) from Payment p join ExclusiveTrip t on t.booking = p.booking where p.status = :status")
    long countByPaymentStatus(@Param("status") PaymentStatus status);

    /** In that status although their day already passed. */
    long countByBookingStatusAndBookingDateBefore(BookingStatus status, LocalDate date);
}
