package com.reservas.api.core.slot.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.core.slot.domain.SlotStatus;

import jakarta.persistence.LockModeType;

public interface SlotRepository extends JpaRepository<Slot, Long> {

    /** Locks the slot row until the transaction ends, so two bookings cannot take the same seat. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Slot s where s.id = :id")
    Optional<Slot> findByIdForUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = "schedule")
    List<Slot> findByOfferingIdAndStatusAndDateBetweenOrderByDateAscDepartureTimeAsc(
            Long offeringId, SlotStatus status, LocalDate from, LocalDate to);

    List<Slot> findByDateBetween(LocalDate from, LocalDate to);

    @EntityGraph(attributePaths = {"offering", "schedule"})
    List<Slot> findByDateOrderByDepartureTimeAscIdAsc(LocalDate date);

    /** Slots of a weekly rule from a date on, locked: no booking can change them meanwhile. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Slot s where s.schedule.id = :scheduleId and s.date >= :from order by s.date, s.id")
    List<Slot> findByScheduleFromForUpdate(@Param("scheduleId") Long scheduleId, @Param("from") LocalDate from);

    /** The same slots without locking them, only to look. */
    List<Slot> findByScheduleIdAndDateGreaterThanEqual(Long scheduleId, LocalDate from);

    /** Slots in a date range, locked. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Slot s where s.date between :from and :to order by s.date, s.id")
    List<Slot> findByDateBetweenForUpdate(@Param("from") LocalDate from, @Param("to") LocalDate to);
}
