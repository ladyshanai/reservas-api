package com.reservas.api.core.offering.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.offering.domain.OfferingStatus;

/** To use a service in an operation, ask {@code OfferingAccess}, which checks that the company has it on. */
public interface OfferingRepository extends JpaRepository<Offering, Long> {

    List<Offering> findByStatusOrderByName(OfferingStatus status);

    List<Offering> findAllByOrderByName();

    Optional<Offering> findByCode(String code);

    /** The ones that share the slots of another (parcels travel on door to door). */
    List<Offering> findByBaseOfferingIdAndStatusNotOrderByName(Long baseOfferingId, OfferingStatus status);

    boolean existsByStatus(OfferingStatus status);
}
