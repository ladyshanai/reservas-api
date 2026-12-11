package com.reservas.api.transfers.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.transfers.domain.ExclusiveTrip;

public interface ExclusiveTripRepository extends JpaRepository<ExclusiveTrip, Long> {

    @EntityGraph(attributePaths = {"booking", "booking.offering"})
    List<ExclusiveTrip> findByBookingUserIdOrderByIdDesc(Long userId);

    @EntityGraph(attributePaths = {"booking", "booking.offering"})
    Optional<ExclusiveTrip> findByIdAndBookingUserId(Long id, Long userId);

    @EntityGraph(attributePaths = {"booking", "booking.offering", "booking.user"})
    List<ExclusiveTrip> findByBookingStatusOrderByBookingDateAscIdAsc(BookingStatus status);

    @EntityGraph(attributePaths = {"booking", "booking.offering", "booking.user"})
    List<ExclusiveTrip> findAllByOrderByBookingDateAscIdAsc();

    @EntityGraph(attributePaths = {"booking", "booking.offering", "booking.user"})
    Optional<ExclusiveTrip> findWithCustomerById(Long id);

    @EntityGraph(attributePaths = {"booking", "booking.offering", "booking.user"})
    List<ExclusiveTrip> findByBookingDateAndBookingStatusInOrderById(LocalDate date, Collection<BookingStatus> statuses);

    boolean existsByConfirmedDate(LocalDate date);

    @Query("select t.confirmedDate from ExclusiveTrip t where t.confirmedDate between :from and :to")
    List<LocalDate> findConfirmedDatesBetween(LocalDate from, LocalDate to);
}
