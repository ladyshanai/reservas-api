package com.reservas.api.core.offering.repository;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.reservas.api.core.offering.domain.OfferingSchedule;

public interface OfferingScheduleRepository extends JpaRepository<OfferingSchedule, Long> {

    /** Active rules that produce concrete slots: fixed time and seat limit. */
    @EntityGraph(attributePaths = "offering")
    List<OfferingSchedule> findByActiveTrueAndDepartureTimeNotNullAndCapacityNotNull();

    /** Active rules of one offering (e.g. the enabled days of an on-request offering). */
    List<OfferingSchedule> findByOfferingIdAndActiveTrue(Long offeringId);

    List<OfferingSchedule> findByOfferingIdOrderByDayOfWeekAscDepartureTimeAsc(Long offeringId);
}
