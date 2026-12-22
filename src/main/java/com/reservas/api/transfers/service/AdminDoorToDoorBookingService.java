package com.reservas.api.transfers.service;

import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.calendar.DateRange;
import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.transfers.domain.BookedDay;
import com.reservas.api.transfers.repository.PassengerTransferRepository;
import com.reservas.api.transfers.web.dto.AdminDoorToDoorBookingResponse;

/** The "Puerta a puerta" view of the panel: the door-to-door bookings of one day, optionally of one status. */
@Service
public class AdminDoorToDoorBookingService {

    /** Bookings that count for a day: cancelled and expired ones no longer travel. */
    private static final Set<BookingStatus> COUNTED = EnumSet.of(BookingStatus.PENDING_PAYMENT,
            BookingStatus.CONFIRMED, BookingStatus.COMPLETED);

    private final PassengerTransferRepository transfers;

    public AdminDoorToDoorBookingService(PassengerTransferRepository transfers) {
        this.transfers = transfers;
    }

    @Transactional(readOnly = true)
    public List<AdminDoorToDoorBookingResponse> dayBookings(LocalDate date, @Nullable BookingStatus status) {
        return transfers.findDayBookings(date, status).stream()
                .map(AdminDoorToDoorBookingResponse::from)
                .toList();
    }

    /** Days of the range (past ones too) that have bookings; the others are left out. */
    @Transactional(readOnly = true)
    public List<BookedDay> bookedDays(DateRange range) {
        return transfers.countBookingsByDay(range.from(), range.to(), COUNTED);
    }
}
