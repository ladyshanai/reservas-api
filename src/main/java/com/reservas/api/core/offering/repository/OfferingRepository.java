package com.reservas.api.core.offering.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.core.offering.domain.Offering;

public interface OfferingRepository extends JpaRepository<Offering, Long> {

    List<Offering> findByActiveTrueOrderByName();

    Optional<Offering> findByCode(String code);

    default Offering getActiveByCode(String code) {
        return findByCode(code).filter(Offering::isActive)
                .orElseThrow(() -> new NotFoundException("El servicio no está disponible."));
    }

    default Offering getActiveById(Long id) {
        return findById(id).filter(Offering::isActive)
                .orElseThrow(() -> new NotFoundException("El servicio no existe."));
    }
}
