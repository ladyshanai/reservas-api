package com.reservas.api.transfers.parcel.repository;

import java.time.LocalDate;
import java.util.Set;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.reservas.api.transfers.parcel.domain.ParcelIntakeClosure;

public interface ParcelIntakeClosureRepository extends JpaRepository<ParcelIntakeClosure, Long> {

    boolean existsBySlotId(Long slotId);

    @Query("select c.slot.id from ParcelIntakeClosure c where c.slot.date between :from and :to")
    Set<Long> findClosedSlotIdsBetween(@Param("from") LocalDate from, @Param("to") LocalDate to);

    @Modifying
    @Query("delete from ParcelIntakeClosure c where c.slot.id = :slotId")
    int deleteBySlotId(@Param("slotId") Long slotId);
}
