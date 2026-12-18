package com.reservas.api.transfers.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.reservas.api.transfers.domain.PassengerTransfer;

public interface PassengerTransferRepository extends JpaRepository<PassengerTransfer, Long> {

    List<PassengerTransfer> findByBookingIdIn(Collection<Long> bookingIds);

    Optional<PassengerTransfer> findByBookingId(Long bookingId);
}
