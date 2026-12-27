package com.reservas.api.transfers.parcel.web;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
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
import com.reservas.api.common.web.IdempotencyKey;
import com.reservas.api.common.web.PublicApi;
import com.reservas.api.common.web.dto.CalendarDayResponse;
import com.reservas.api.core.bookingaccess.web.BrowserKeyCookie;
import com.reservas.api.core.offering.web.RequiresOffering;
import com.reservas.api.transfers.parcel.service.ParcelPhotoService;
import com.reservas.api.transfers.parcel.service.ParcelService;
import com.reservas.api.transfers.parcel.service.ParcelSlotService;
import com.reservas.api.transfers.parcel.web.dto.CreateParcelRequest;
import com.reservas.api.transfers.parcel.web.dto.ParcelPhotoResponse;
import com.reservas.api.transfers.parcel.web.dto.ParcelSlotResponse;
import com.reservas.api.transfers.shared.TransferOfferings;
import com.reservas.api.transfers.shared.web.OnlineBookingRequests;
import com.reservas.api.transfers.shared.web.dto.CustomerBookingResponse;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

/** Customers ask for a parcel to be taken on a departure, without an account. */
@RestController
@RequestMapping(PublicApi.BASE)
public class PublicParcelController {

    private final ParcelService parcels;
    private final ParcelSlotService parcelSlots;
    private final ParcelPhotoService parcelPhotos;
    private final OnlineBookingRequests onlineBookings;
    private final BrowserKeyCookie cookie;

    public PublicParcelController(ParcelService parcels, ParcelSlotService parcelSlots, ParcelPhotoService parcelPhotos,
                                  OnlineBookingRequests onlineBookings, BrowserKeyCookie cookie) {
        this.parcels = parcels;
        this.parcelSlots = parcelSlots;
        this.parcelPhotos = parcelPhotos;
        this.onlineBookings = onlineBookings;
        this.cookie = cookie;
    }

    /** Departures that still take parcels (full of passengers or not); with includeClosed, also the ones that do not. */
    @GetMapping("/parcel-slots")
    @RequiresOffering(TransferOfferings.PARCEL)
    public List<ParcelSlotResponse> parcelSlots(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "false") boolean includeClosed) {
        return parcelSlots.departures(from, to).stream()
                .filter(departure -> includeClosed || departure.takesParcels())
                .map(ParcelSlotResponse::from)
                .toList();
    }

    /** Month view of the parcel page: days whose departures still take parcels (AVAILABLE) or not (FULL). */
    @GetMapping("/parcel-calendar")
    @RequiresOffering(TransferOfferings.PARCEL)
    public List<CalendarDayResponse> parcelCalendar(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return parcelSlots.calendar(new DateRange(from, to)).stream().map(CalendarDayResponse::from).toList();
    }

    @PostMapping("/parcels")
    @RequiresOffering(TransferOfferings.PARCEL)
    @ResponseStatus(HttpStatus.CREATED)
    public CustomerBookingResponse requestParcel(
            @Valid @RequestBody CreateParcelRequest request,
            @RequestHeader(name = IdempotencyKey.HEADER, required = false) UUID requestId, HttpServletRequest http,
            HttpServletResponse response) {
        return onlineBookings.book(request.customer(), requestId, http, response,
                booking -> parcels.request(booking, request.slotId(), request.toDetails()));
    }

    /** One photo per request: multipart field "photo". */
    @PostMapping(path = "/parcels/{code}/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @RequiresOffering(TransferOfferings.PARCEL)
    @ResponseStatus(HttpStatus.CREATED)
    public ParcelPhotoResponse addParcelPhoto(@PathVariable String code,
                                              @RequestPart("photo") MultipartFile photo, HttpServletRequest http) {
        if (photo.isEmpty()) {
            throw new BusinessRuleException("La foto está vacía.");
        }
        return ParcelPhotoResponse.from(parcelPhotos.add(code, cookie.read(http), bytesOf(photo)));
    }

    private static byte[] bytesOf(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
