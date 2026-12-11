package com.reservas.api.transfers.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.transfers.domain.Parcel;

import jakarta.persistence.LockModeType;

public interface ParcelRepository extends JpaRepository<Parcel, Long> {

    @EntityGraph(attributePaths = {"booking", "booking.offering", "booking.slot"})
    List<Parcel> findByBookingUserIdOrderByIdDesc(Long userId);

    @EntityGraph(attributePaths = {"booking", "booking.offering", "booking.slot"})
    Optional<Parcel> findByIdAndBookingUserId(Long id, Long userId);

    @EntityGraph(attributePaths = {"booking", "booking.offering", "booking.slot", "booking.user"})
    List<Parcel> findByBookingStatusOrderByBookingDateAscIdAsc(BookingStatus status);

    @EntityGraph(attributePaths = {"booking", "booking.offering", "booking.slot", "booking.user"})
    List<Parcel> findAllByOrderByBookingDateAscIdAsc();

    @EntityGraph(attributePaths = {"booking", "booking.offering", "booking.slot", "booking.user"})
    Optional<Parcel> findWithCustomerById(Long id);

    @EntityGraph(attributePaths = {"booking", "booking.offering", "booking.slot", "booking.user"})
    List<Parcel> findByBookingIdInOrderById(Collection<Long> bookingIds);

    /** Locks the parcel row, so two uploads at the same time cannot exceed the photo limit. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Parcel p where p.id = :id")
    Optional<Parcel> findByIdForUpdate(Long id);
}
