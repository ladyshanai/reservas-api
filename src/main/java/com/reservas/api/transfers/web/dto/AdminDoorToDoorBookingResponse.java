package com.reservas.api.transfers.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalTime;

import org.springframework.lang.Nullable;

import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.core.booking.web.dto.CustomerResponse;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.payment.service.PaymentSummaries.PaymentSummary;
import com.reservas.api.transfers.domain.PassengerTransfer;

/**
 * One door-to-door booking as Carlos sees it in the panel: the departure, who travels, where to and how much.
 * paymentDueAt: until when an unpaid booking holds its seats. payment: null while nobody tried to pay it.
 */
public record AdminDoorToDoorBookingResponse(Long bookingId, String bookingCode, BookingStatus status, int seats,
                                             CustomerResponse customer, LocalTime departureTime, String route,
                                             String offeringName, String originAddress,
                                             String destinationAddress, String flightCode,
                                             BigDecimal appliedPrice, Instant paymentDueAt,
                                             @Nullable PaymentSummary payment) {

    public static AdminDoorToDoorBookingResponse from(PassengerTransfer transfer, @Nullable PaymentSummary payment) {
        Booking booking = transfer.getBooking();
        Slot slot = booking.getSlot();
        return new AdminDoorToDoorBookingResponse(booking.getId(), booking.getCode(), booking.getStatus(),
                booking.getSeats(), CustomerResponse.from(booking.getCustomer()), slot.getDepartureTime(),
                slot.getRoute(), slot.getOffering().getName(), transfer.getOriginAddress(),
                transfer.getDestinationAddress(), transfer.getFlightCode(),
                booking.getAppliedPrice(), booking.getPaymentDueAt(), payment);
    }
}
