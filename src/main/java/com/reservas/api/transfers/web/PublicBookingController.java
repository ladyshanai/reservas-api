package com.reservas.api.transfers.web;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.reservas.api.common.calendar.DateRange;
import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.phone.PhoneFormat;
import com.reservas.api.common.web.ClientIp;
import com.reservas.api.common.web.IdempotencyKey;
import com.reservas.api.common.web.PublicApi;
import com.reservas.api.common.web.dto.CalendarDayResponse;
import com.reservas.api.core.booking.web.dto.CustomerRequest;
import com.reservas.api.core.slot.web.dto.SlotResponse;
import com.reservas.api.transfers.service.BookingRetries;
import com.reservas.api.transfers.service.CustomerBooking;
import com.reservas.api.transfers.service.CustomerBookingService;
import com.reservas.api.transfers.service.CustomerBookingService.BookingAccess;
import com.reservas.api.transfers.service.DoorToDoorBookingService;
import com.reservas.api.transfers.service.ExclusiveTripService;
import com.reservas.api.transfers.service.NewBooking;
import com.reservas.api.transfers.service.ParcelPhotoService;
import com.reservas.api.transfers.service.ParcelService;
import com.reservas.api.transfers.service.ParcelSlotService;
import com.reservas.api.transfers.web.dto.AvailableDayResponse;
import com.reservas.api.transfers.web.dto.BookingLookupRequest;
import com.reservas.api.transfers.web.dto.CreateDoorToDoorBookingRequest;
import com.reservas.api.transfers.web.dto.CreateExclusiveTripRequest;
import com.reservas.api.transfers.web.dto.CreateParcelRequest;
import com.reservas.api.transfers.web.dto.CustomerBookingResponse;
import com.reservas.api.transfers.web.dto.ParcelPhotoResponse;
import com.reservas.api.transfers.web.dto.UpdateCustomerBookingRequest;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

/**
 * Public layer of transfers: customers book and manage their bookings without an account.
 * Every new booking answers with its code; later, code + phone give access to it.
 */
@RestController
@RequestMapping(PublicApi.BASE)
public class PublicBookingController {

    private final DoorToDoorBookingService doorToDoor;
    private final ParcelService parcels;
    private final ParcelSlotService parcelSlots;
    private final ParcelPhotoService parcelPhotos;
    private final ExclusiveTripService exclusiveTrips;
    private final CustomerBookingService customerBookings;
    private final BookingRetries retries;
    private final PhoneFormat phones;

    public PublicBookingController(DoorToDoorBookingService doorToDoor, ParcelService parcels,
                                   ParcelSlotService parcelSlots, ParcelPhotoService parcelPhotos,
                                   ExclusiveTripService exclusiveTrips, CustomerBookingService customerBookings,
                                   BookingRetries retries, PhoneFormat phones) {
        this.doorToDoor = doorToDoor;
        this.parcels = parcels;
        this.parcelSlots = parcelSlots;
        this.parcelPhotos = parcelPhotos;
        this.exclusiveTrips = exclusiveTrips;
        this.customerBookings = customerBookings;
        this.retries = retries;
        this.phones = phones;
    }

    @PostMapping("/bookings")
    @ResponseStatus(HttpStatus.CREATED)
    public CustomerBookingResponse bookDoorToDoor(
            @Valid @RequestBody CreateDoorToDoorBookingRequest request,
            @RequestHeader(name = IdempotencyKey.HEADER, required = false) UUID requestId, HttpServletRequest http) {
        return bookOnce(newBooking(request.customer(), requestId, http),
                booking -> doorToDoor.book(booking, request.toCommand()));
    }

    /** Departures that still take parcels (full of passengers or not). */
    @GetMapping("/parcel-slots")
    public List<SlotResponse> parcelSlots(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return parcelSlots.openSlots(from, to).stream().map(SlotResponse::from).toList();
    }

    /** Month view of the parcel page: days whose departures still take parcels (AVAILABLE) or not (FULL). */
    @GetMapping("/parcel-calendar")
    public List<CalendarDayResponse> parcelCalendar(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return parcelSlots.calendar(new DateRange(from, to)).stream().map(CalendarDayResponse::from).toList();
    }

    @PostMapping("/parcels")
    @ResponseStatus(HttpStatus.CREATED)
    public CustomerBookingResponse requestParcel(
            @Valid @RequestBody CreateParcelRequest request,
            @RequestHeader(name = IdempotencyKey.HEADER, required = false) UUID requestId, HttpServletRequest http) {
        return bookOnce(newBooking(request.customer(), requestId, http),
                booking -> parcels.request(booking, request.slotId(), request.toDetails()));
    }

    /** One photo per request: multipart field "photo", plus the form field "phone" that proves the parcel is yours. */
    @PostMapping(path = "/parcels/{code}/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ParcelPhotoResponse addParcelPhoto(@PathVariable String code, @RequestParam("phone") String phone,
                                              @RequestPart("photo") MultipartFile photo, HttpServletRequest http) {
        if (photo.isEmpty()) {
            throw new BusinessRuleException("La foto está vacía.");
        }
        return ParcelPhotoResponse.from(parcelPhotos.add(new BookingAccess(code, phone, ClientIp.of(http)),
                bytesOf(photo)));
    }

    /** Days that still take an exclusive trip (for the booking calendar). */
    @GetMapping("/exclusive-trips/available-days")
    public List<AvailableDayResponse> availableDays(@RequestParam(required = false) LocalDate from,
                                                    @RequestParam(required = false) LocalDate to) {
        return exclusiveTrips.availableDays(from, to).stream().map(AvailableDayResponse::from).toList();
    }

    /** Month view of the exclusive trip page: free days (AVAILABLE) and days already taken (FULL). */
    @GetMapping("/exclusive-trips/calendar")
    public List<CalendarDayResponse> exclusiveTripCalendar(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return exclusiveTrips.calendar(new DateRange(from, to)).stream().map(CalendarDayResponse::from).toList();
    }

    @PostMapping("/exclusive-trips")
    @ResponseStatus(HttpStatus.CREATED)
    public CustomerBookingResponse requestExclusiveTrip(
            @Valid @RequestBody CreateExclusiveTripRequest request,
            @RequestHeader(name = IdempotencyKey.HEADER, required = false) UUID requestId, HttpServletRequest http) {
        return bookOnce(newBooking(request.customer(), requestId, http),
                booking -> exclusiveTrips.book(booking, request.toDetails()));
    }

    /** Looks up a booking by code and phone. A POST, so neither ends up in URLs or access logs. */
    @PostMapping("/booking-lookups")
    public CustomerBookingResponse lookUp(@Valid @RequestBody BookingLookupRequest request, HttpServletRequest http) {
        return CustomerBookingResponse.from(customerBookings.find(
                new BookingAccess(request.code(), request.phone(), ClientIp.of(http))));
    }

    /** Cancel, or answer a quote (CONFIRMED accepts it, REJECTED turns it down). */
    @PatchMapping("/bookings/{code}")
    public CustomerBookingResponse changeStatus(@PathVariable String code,
                                               @Valid @RequestBody UpdateCustomerBookingRequest request,
                                               HttpServletRequest http) {
        return CustomerBookingResponse.from(customerBookings.changeStatus(
                new BookingAccess(code, request.phone(), ClientIp.of(http)), request.status()));
    }

    private CustomerBookingResponse bookOnce(NewBooking request, Function<NewBooking, CustomerBooking> service) {
        return CustomerBookingResponse.from(
                retries.bookOnce(request.requestId(), request.customer(), () -> service.apply(request)));
    }

    private NewBooking newBooking(CustomerRequest customer, UUID requestId, HttpServletRequest http) {
        return new NewBooking(customer.toCustomer(phones), ClientIp.of(http), customer.channel(), requestId);
    }

    private static byte[] bytesOf(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
