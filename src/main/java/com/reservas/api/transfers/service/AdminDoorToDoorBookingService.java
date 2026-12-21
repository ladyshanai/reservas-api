package com.reservas.api.transfers.service;

import java.time.LocalDate;
import java.util.List;

import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.transfers.repository.PassengerTransferRepository;
import com.reservas.api.transfers.web.dto.AdminDoorToDoorBookingResponse;

/** The "Puerta a puerta" view of the panel: the door-to-door bookings of one day, optionally of one status. */
@Service
public class AdminDoorToDoorBookingService {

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
}
