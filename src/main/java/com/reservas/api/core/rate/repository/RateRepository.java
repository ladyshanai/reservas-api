package com.reservas.api.core.rate.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.reservas.api.core.rate.domain.Rate;

public interface RateRepository extends JpaRepository<Rate, Long> {

    /** Rate in force on a date: the latest one of that variant that started on or before that day. */
    Optional<Rate> findFirstByOfferingIdAndVariantAndValidFromLessThanEqualOrderByValidFromDesc(
            Long offeringId, String variant, LocalDate date);

    List<Rate> findByOfferingIdOrderByValidFromDesc(Long offeringId);

    /** Rates of a variant that start after the given date, nearest first. */
    List<Rate> findByOfferingIdAndVariantAndValidFromAfterOrderByValidFromAsc(
            Long offeringId, String variant, LocalDate date);

    boolean existsByOfferingIdAndVariantAndValidFrom(Long offeringId, String variant, LocalDate validFrom);
}
