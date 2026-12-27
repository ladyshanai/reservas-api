package com.reservas.api.transfers.doortodoor.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.ContactChannel;
import com.reservas.api.core.booking.domain.Customer;
import com.reservas.api.core.booking.repository.BookingRepository;
import com.reservas.api.core.booking.service.BookingCreated;
import com.reservas.api.core.booking.service.BookingIntake;
import com.reservas.api.core.booking.service.PaymentDeadline;
import com.reservas.api.core.company.domain.PaymentMethod;
import com.reservas.api.core.company.service.CompanyBookingRules;
import com.reservas.api.core.company.service.CompanyPaymentMethods;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.offering.domain.PricingMode;
import com.reservas.api.core.offering.service.OfferingAccess;
import com.reservas.api.core.offering.service.ScheduleRules;
import com.reservas.api.core.offering.service.ScheduleRules.ScheduleKind;
import com.reservas.api.core.rate.service.RateService;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.core.slot.repository.SlotRepository;
import com.reservas.api.transfers.doortodoor.domain.PassengerTransfer;
import com.reservas.api.transfers.doortodoor.repository.PassengerTransferRepository;
import com.reservas.api.transfers.shared.service.CustomerBooking;
import com.reservas.api.transfers.shared.service.NewBooking;

/**
 * Books seats on a fixed-price slot (door to door). The booking waits for its payment holding the seats.
 * The slot row is locked during the transaction, so two customers can never take the same last seat.
 */
@Service
public class DoorToDoorBookingService {

    private final SlotRepository slots;
    private final OfferingAccess offerings;
    private final BookingRepository bookings;
    private final PassengerTransferRepository transfers;
    private final BookingIntake intake;
    private final RateService rates;
    private final PaymentDeadline deadline;
    private final CompanyPaymentMethods paymentMethods;
    private final CompanyBookingRules rules;
    private final ApplicationEventPublisher events;
    private final ScheduleRules scheduleRules;
    private final Clock clock;

    public DoorToDoorBookingService(SlotRepository slots, OfferingAccess offerings, BookingRepository bookings,
                                    PassengerTransferRepository transfers, BookingIntake intake, RateService rates,
                                    PaymentDeadline deadline, CompanyPaymentMethods paymentMethods,
                                    CompanyBookingRules rules,
                                    ApplicationEventPublisher events, ScheduleRules scheduleRules, Clock clock) {
        this.slots = slots;
        this.offerings = offerings;
        this.bookings = bookings;
        this.transfers = transfers;
        this.intake = intake;
        this.rates = rates;
        this.deadline = deadline;
        this.paymentMethods = paymentMethods;
        this.rules = rules;
        this.events = events;
        this.scheduleRules = scheduleRules;
        this.clock = clock;
    }

    /**
     * A customer books on the web.
     *
     * @param chosen how they will pay; null if there was nothing to choose
     */
    @Transactional
    public CustomerBooking book(NewBooking newBooking, DoorToDoorBooking request, @Nullable PaymentMethod chosen) {
        Slot slot = lockSlot(request.slotId());
        BigDecimal unitPrice = unitPriceOf(slot);
        PaymentMethod method = paymentMethods.choose(chosen);
        String code = intake.admit(newBooking.customer(), newBooking.network());
        return hold(slot, request, newBooking.customer(), newBooking.notifyBy(), newBooking.requestId(), code,
                unitPrice, method, deadline.forCustomer(method, slot.departsAt()));
    }

    /**
     * The company books for a customer who called, wrote or came in person. Same availability, price and
     * payment as on the web; only the time to pay is longer.
     */
    @Transactional
    public CustomerBooking bookManually(Customer customer, ContactChannel notifyBy, UUID requestId,
                                        DoorToDoorBooking request) {
        Slot slot = lockSlot(request.slotId());
        BigDecimal unitPrice = unitPriceOf(slot);
        String code = intake.admitManual(customer);
        return hold(slot, request, customer, notifyBy, requestId, code, unitPrice, null,
                deadline.forDirectPayment(slot.departsAt()));
    }

    private Slot lockSlot(Long slotId) {
        return slots.findByIdForUpdate(slotId).orElseThrow(() -> new NotFoundException("La salida no existe."));
    }

    private BigDecimal unitPriceOf(Slot slot) {
        Offering offering = offerings.holdEnabled(slot.getOffering());
        if (offering.getPricingMode() != PricingMode.FIXED
                || scheduleRules.kindOf(offering) != ScheduleKind.FIXED_DEPARTURE) {
            throw new BusinessRuleException("Este servicio no se reserva por salida con precio fijo.");
        }
        return rates.priceOn(offering.getId(), slot.getRouteId(), slot.getDate());
    }

    /** Takes the seats while the customer pays; unpaid by then, they are given back. */
    private CustomerBooking hold(Slot slot, DoorToDoorBooking request, Customer customer, ContactChannel notifyBy,
                                 UUID requestId, String code, BigDecimal unitPrice, @Nullable PaymentMethod method,
                                 Instant paymentDueAt) {
        slot.bookSeats(request.seats(), LocalDateTime.now(clock));
        Booking booking = bookings.save(Booking.awaitingPayment(code, customer, slot.getOffering(), slot,
                request.seats(), unitPrice.multiply(BigDecimal.valueOf(request.seats())), paymentDueAt)
                .requestedAs(requestId).toBePaidWith(method)
                .withCancellationNotice(rules.current().cancellationNoticeHours()));
        PassengerTransfer transfer = transfers.save(new PassengerTransfer(booking, request.originAddress(),
                request.destinationAddress(), request.flightCode()));
        events.publishEvent(BookingCreated.of(booking, notifyBy));
        return CustomerBooking.of(transfer);
    }

    /** Data needed to book door to door, already validated by the web layer. */
    public record DoorToDoorBooking(Long slotId, int seats, String originAddress, String destinationAddress,
                                    String flightCode) {
    }
}
