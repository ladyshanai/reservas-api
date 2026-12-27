package com.reservas.api.core.bookingaccess.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.reservas.api.core.bookingaccess.domain.BookingAccessEvent;

public interface BookingAccessEventRepository extends JpaRepository<BookingAccessEvent, Long> {
}
