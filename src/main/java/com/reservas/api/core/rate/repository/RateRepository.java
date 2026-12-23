package com.reservas.api.core.rate.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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

    /** Which prices are in force on a date (current company), without repeating. */
    @Query("""
            select distinct new com.reservas.api.core.rate.repository.PricedVariant(r.offering.id, r.variant)
            from Rate r
            where r.validFrom <= :date""")
    Set<PricedVariant> findPricedVariantsOn(@Param("date") LocalDate date);
}
