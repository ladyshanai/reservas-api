package com.reservas.api.core.rate.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.reservas.api.core.rate.domain.Rate;

public interface RateRepository extends JpaRepository<Rate, Long> {

    /** Rate in force on a date: the latest one that started on or before that day. */
    Optional<Rate> findFirstByOfferingIdAndValidFromLessThanEqualOrderByValidFromDesc(Long offeringId, LocalDate date);

    List<Rate> findByOfferingIdOrderByValidFromDesc(Long offeringId);

    /** Rates that start after the given date, nearest first. */
    List<Rate> findByOfferingIdAndValidFromAfterOrderByValidFromAsc(Long offeringId, LocalDate date);

    boolean existsByOfferingIdAndValidFrom(Long offeringId, LocalDate validFrom);
}
