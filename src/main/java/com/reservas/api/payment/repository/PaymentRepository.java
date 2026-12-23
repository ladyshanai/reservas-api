package com.reservas.api.payment.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.reservas.api.payment.domain.Payment;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findByBookingId(Long bookingId);

    @EntityGraph(attributePaths = "booking")
    Optional<Payment> findByExternalId(String externalId);

    @EntityGraph(attributePaths = "booking")
    List<Payment> findByBookingIdIn(Collection<Long> bookingIds);
}
