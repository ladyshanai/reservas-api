package com.reservas.api.core.route.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.reservas.api.core.route.domain.Route;


public interface RouteRepository extends JpaRepository<Route, Long> {

    List<Route> findAllByOrderByName();

    /** The ones offered in trips with an agreed time. */
    List<Route> findByOnRequestTrueAndActiveTrueOrderByName();

    boolean existsByActiveTrue();

    Optional<Route> findFirstByNameIgnoreCase(String name);
}
