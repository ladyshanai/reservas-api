package com.reservas.api.core.bookingaccess.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.reservas.api.core.bookingaccess.domain.BookingAccessCode;

public interface BookingAccessCodeRepository extends JpaRepository<BookingAccessCode, Long> {

    Optional<BookingAccessCode> findByBookingId(Long bookingId);

    List<BookingAccessCode> findByExpiresAtLessThanEqual(Instant now);

    /** Uses the code up. Of several requests at once, only one gets a 1: the database deletes the row once. */
    @Modifying
    @Query("delete from BookingAccessCode c where c.id = :id")
    int consume(@Param("id") Long id);
}
