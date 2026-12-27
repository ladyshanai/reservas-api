package com.reservas.api.core.rate.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import org.jspecify.annotations.Nullable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.reservas.api.core.rate.domain.Rate;

public interface RateRepository extends JpaRepository<Rate, Long> {

    List<Rate> findByOfferingIdOrderByValidFromDesc(Long offeringId);

    List<Rate> findByOfferingIdIn(Collection<Long> offeringIds);

    /** routeId null: the price of every route without its own. */
    @Query("""
            select count(r) > 0 from Rate r
            where r.offering.id = :offeringId and r.variant = :variant and r.validFrom = :validFrom
              and r.route.id is not distinct from :routeId""")
    boolean existsStartingOn(@Param("offeringId") Long offeringId, @Param("variant") String variant,
                             @Param("routeId") @Nullable Long routeId, @Param("validFrom") LocalDate validFrom);
}
