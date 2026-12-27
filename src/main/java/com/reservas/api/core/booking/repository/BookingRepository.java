package com.reservas.api.core.booking.repository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Limit;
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

    @EntityGraph(attributePaths = {"offering", "slot"})
    List<Booking> findBySlotIdInAndStatusInOrderById(Collection<Long> slotIds, Collection<BookingStatus> statuses);

    @EntityGraph(attributePaths = {"offering", "slot", "slot.offering"})
    List<Booking> findByDateBetweenAndStatusInOrderByDateAscId(LocalDate from, LocalDate to,
                                                               Collection<BookingStatus> statuses);

    boolean existsBySlotId(Long slotId);

    /**
     * Bookings each offering still has to finish (current company); the ones without any are left out. A paid seat
     * whose departure was before today is finished: nobody marks it, unlike parcels and exclusive trips.
     */
    @Query("""
            select new com.reservas.api.core.booking.repository.OfferingBookings(b.offering.id, count(b))
            from Booking b
            where b.status in :active
              and not (b.seats > 0 and b.status = BookingStatus.CONFIRMED and b.date < :today)
            group by b.offering.id""")
    List<OfferingBookings> countUnfinishedByOffering(@Param("active") Collection<BookingStatus> active,
                                                     @Param("today") LocalDate today);

    /** Unpaid bookings whose time to pay ran out (current company). */
    @Query("select b.id from Booking b where b.status = :status and b.paymentDueAt <= :now order by b.id")
    List<Long> findIdsAwaitingPaymentDueBy(@Param("status") BookingStatus status, @Param("now") Instant now);

    /** Bookings in time that are not to be paid online: the company has to record their payment. Soonest first. */
    @EntityGraph(attributePaths = "offering")
    @Query("""
            select b from Booking b
            where b.status = BookingStatus.PENDING_PAYMENT and b.paymentDueAt > :now
              and (b.paymentMethod is null or b.paymentMethod <> PaymentMethod.ONLINE)
            order by b.paymentDueAt, b.id""")
    List<Booking> findAwaitingDirectPayment(@Param("now") Instant now, Limit limit);

    long countByStatusInAndDateGreaterThanEqual(Collection<BookingStatus> statuses, LocalDate from);
}
