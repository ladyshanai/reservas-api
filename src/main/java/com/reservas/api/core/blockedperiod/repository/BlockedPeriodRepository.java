package com.reservas.api.core.blockedperiod.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.reservas.api.core.blockedperiod.domain.BlockedPeriod;

public interface BlockedPeriodRepository extends JpaRepository<BlockedPeriod, Long> {

    /** Blocked periods that overlap the [from, to] range. */
    List<BlockedPeriod> findByStartDateLessThanEqualAndEndDateGreaterThanEqual(LocalDate to, LocalDate from);

    @EntityGraph(attributePaths = "offering")
    List<BlockedPeriod> findByEndDateGreaterThanEqualOrderByStartDate(LocalDate date);
}
