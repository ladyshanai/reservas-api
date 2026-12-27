package com.reservas.api.core.offering.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.reservas.api.core.offering.domain.OfferingSchedule;

public interface OfferingScheduleRepository extends JpaRepository<OfferingSchedule, Long> {

    @Override
    @EntityGraph(attributePaths = "route")
    Optional<OfferingSchedule> findById(Long id);

    /** Active rules that produce concrete slots: the ones with a fixed time. */
    @EntityGraph(attributePaths = {"offering", "route"})
    List<OfferingSchedule> findByActiveTrueAndDepartureTimeNotNull();

    /** Active rules of one offering (e.g. the enabled days of an on-request offering). */
    @EntityGraph(attributePaths = "route")
    List<OfferingSchedule> findByOfferingIdAndActiveTrue(Long offeringId);

    @EntityGraph(attributePaths = "route")
    List<OfferingSchedule> findByOfferingIdOrderByDayOfWeekAscDepartureTimeAsc(Long offeringId);

    @EntityGraph(attributePaths = "offering")
    Optional<OfferingSchedule> findFirstByRoute_IdAndActiveTrue(Long routeId);

    boolean existsByActiveTrue();
}
