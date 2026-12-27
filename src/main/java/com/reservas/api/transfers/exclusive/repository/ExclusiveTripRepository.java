package com.reservas.api.transfers.exclusive.repository;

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
import com.reservas.api.transfers.exclusive.domain.ExclusiveTrip;

public interface ExclusiveTripRepository extends JpaRepository<ExclusiveTrip, Long> {

    @EntityGraph(attributePaths = {"booking", "booking.offering"})
    Optional<ExclusiveTrip> findByBookingId(Long bookingId);

    @EntityGraph(attributePaths = "booking")
    List<ExclusiveTrip> findByBookingIdIn(Collection<Long> bookingIds);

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

    /** Cancelled trips that were paid through that provider and not refunded, unless the service is disabled. */
    @Query("""
            select count(t) from Payment p join p.booking b join ExclusiveTrip t on t.booking = b
            where p.status = PaymentStatus.APPROVED and p.provider = :provider and b.status = BookingStatus.CANCELLED
              and b.offering.status <> OfferingStatus.DISABLED""")
    long countCancelledAndPaid(@Param("provider") String provider);

    /** In that status although their day already passed. */
    long countByBookingStatusAndBookingDateBefore(BookingStatus status, LocalDate date);
}
