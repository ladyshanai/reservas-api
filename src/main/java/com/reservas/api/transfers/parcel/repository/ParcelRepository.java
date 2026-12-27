package com.reservas.api.transfers.parcel.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.transfers.parcel.domain.Parcel;

import jakarta.persistence.LockModeType;

public interface ParcelRepository extends JpaRepository<Parcel, Long> {

    @EntityGraph(attributePaths = {"booking", "booking.offering", "booking.slot"})
    Optional<Parcel> findByBookingId(Long bookingId);

    @EntityGraph(attributePaths = {"booking", "booking.offering", "booking.slot"})
    List<Parcel> findByBookingStatusOrderByBookingDateAscIdAsc(BookingStatus status);

    @EntityGraph(attributePaths = {"booking", "booking.offering", "booking.slot"})
    List<Parcel> findAllByOrderByBookingDateAscIdAsc();

    @EntityGraph(attributePaths = {"booking", "booking.offering", "booking.slot"})
    Optional<Parcel> findWithCustomerById(Long id);

    @EntityGraph(attributePaths = {"booking", "booking.offering", "booking.slot"})
    List<Parcel> findByBookingIdInOrderById(Collection<Long> bookingIds);

    /** Locks the parcel row, so two uploads at the same time cannot exceed the photo limit. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Parcel p where p.booking.id = :bookingId")
    Optional<Parcel> findByBookingIdForUpdate(Long bookingId);

    long countByBookingStatus(BookingStatus status);

    /** In that status although their day already passed. */
    long countByBookingStatusAndBookingDateBefore(BookingStatus status, LocalDate date);
}
