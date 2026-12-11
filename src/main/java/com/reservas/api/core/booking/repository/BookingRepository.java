package com.reservas.api.core.booking.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.BookingStatus;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    @EntityGraph(attributePaths = {"offering", "slot"})
    List<Booking> findByUserIdOrderByDateDescIdDesc(Long userId);

    @EntityGraph(attributePaths = {"offering", "slot"})
    Optional<Booking> findByIdAndUserId(Long id, Long userId);

    @EntityGraph(attributePaths = {"offering", "slot", "user"})
    List<Booking> findBySlotIdInAndStatusInOrderById(Collection<Long> slotIds, Collection<BookingStatus> statuses);

    @EntityGraph(attributePaths = {"offering", "slot", "slot.offering", "user"})
    List<Booking> findByDateBetweenAndStatusInOrderByDateAscId(LocalDate from, LocalDate to,
                                                               Collection<BookingStatus> statuses);

    boolean existsBySlotId(Long slotId);
}
