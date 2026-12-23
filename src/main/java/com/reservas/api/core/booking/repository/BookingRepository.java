package com.reservas.api.core.booking.repository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.BookingStatus;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    @EntityGraph(attributePaths = {"offering", "slot"})
    Optional<Booking> findByCode(String code);

    @EntityGraph(attributePaths = {"offering", "slot"})
    Optional<Booking> findByRequestId(UUID requestId);

    boolean existsByCode(String code);

    /** Bookings a phone made since the given moment (daily limit). */
    long countByCustomerPhoneAndCreatedAtGreaterThanEqual(String phone, Instant since);

    @EntityGraph(attributePaths = {"offering", "slot"})
    List<Booking> findBySlotIdInAndStatusInOrderById(Collection<Long> slotIds, Collection<BookingStatus> statuses);

    @EntityGraph(attributePaths = {"offering", "slot", "slot.offering"})
    List<Booking> findByDateBetweenAndStatusInOrderByDateAscId(LocalDate from, LocalDate to,
                                                               Collection<BookingStatus> statuses);

    boolean existsBySlotId(Long slotId);

    /** Unpaid bookings whose time to pay ran out (current company). */
    @Query("select b.id from Booking b where b.status = :status and b.paymentDueAt <= :now order by b.id")
    List<Long> findIdsAwaitingPaymentDueBy(@Param("status") BookingStatus status, @Param("now") Instant now);
}
