package com.reservas.api.transfers.doortodoor.service;

import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.calendar.DateRange;
import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.core.booking.service.BookingService;
import com.reservas.api.payment.service.PaymentSummaries;
import com.reservas.api.payment.service.PaymentSummaries.PaymentSummary;
import com.reservas.api.transfers.doortodoor.domain.BookedDay;
import com.reservas.api.transfers.doortodoor.domain.PassengerTransfer;
import com.reservas.api.transfers.doortodoor.repository.PassengerTransferRepository;
import com.reservas.api.transfers.doortodoor.web.dto.AdminDoorToDoorBookingResponse;

/** The "Puerta a puerta" view of the panel: the door-to-door bookings of one day, and cancelling one of them. */
@Service
public class AdminDoorToDoorBookingService {

    /** Bookings that count for a day: cancelled and expired ones no longer travel. */
    private static final Set<BookingStatus> COUNTED = EnumSet.of(BookingStatus.PENDING_PAYMENT,
            BookingStatus.CONFIRMED, BookingStatus.COMPLETED);

    private final PassengerTransferRepository transfers;
    private final BookingService seatBookings;
    private final PaymentSummaries payments;

    public AdminDoorToDoorBookingService(PassengerTransferRepository transfers, BookingService seatBookings,
                                         PaymentSummaries payments) {
        this.transfers = transfers;
        this.seatBookings = seatBookings;
        this.payments = payments;
    }

    @Transactional(readOnly = true)
    public List<AdminDoorToDoorBookingResponse> dayBookings(LocalDate date, @Nullable BookingStatus status) {
        return responses(transfers.findDayBookings(date, status));
    }

    /**
     * The company can only cancel a booking here, paid or not, under the same rules as its customer.
     * Cancelling a paid booking gives no money back: the company decides it apart (see PaymentService.refund).
     */
    @Transactional
    public AdminDoorToDoorBookingResponse changeStatus(Long bookingId, BookingStatus newStatus) {
        if (newStatus != BookingStatus.CANCELLED) {
            throw new BusinessRuleException("Solo se puede cancelar la reserva.");
        }
        PassengerTransfer transfer = transfers.findByBookingId(bookingId)
                .orElseThrow(() -> new NotFoundException("La reserva no existe."));
        seatBookings.cancelSeats(transfer.getBooking());
        return responses(List.of(transfer)).getFirst();
    }

    private List<AdminDoorToDoorBookingResponse> responses(List<PassengerTransfer> found) {
        Map<Long, PaymentSummary> byBooking = payments.of(
                found.stream().map(transfer -> transfer.getBooking().getId()).toList());
        return found.stream()
                .map(transfer -> AdminDoorToDoorBookingResponse.from(transfer,
                        byBooking.get(transfer.getBooking().getId())))
                .toList();
    }

    /** Days of the range (past ones too) that have bookings; the others are left out. */
    @Transactional(readOnly = true)
    public List<BookedDay> bookedDays(DateRange range) {
        return transfers.countBookingsByDay(range.from(), range.to(), COUNTED);
    }
}
