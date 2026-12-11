package com.reservas.api.transfers.web;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.core.slot.web.dto.SlotResponse;
import com.reservas.api.transfers.service.ParcelPhotoService;
import com.reservas.api.transfers.service.ParcelPhotoService.PhotoFile;
import com.reservas.api.transfers.service.ParcelService;
import com.reservas.api.transfers.service.ParcelSlotService;
import com.reservas.api.transfers.web.dto.CreateParcelRequest;
import com.reservas.api.transfers.web.dto.ParcelPhotoResponse;
import com.reservas.api.transfers.web.dto.ParcelResponse;
import com.reservas.api.transfers.web.dto.UpdateStatusRequest;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/parcels")
public class ParcelController {

    private final ParcelService parcelService;
    private final ParcelPhotoService photoService;
    private final ParcelSlotService parcelSlots;

    public ParcelController(ParcelService parcelService, ParcelPhotoService photoService,
                            ParcelSlotService parcelSlots) {
        this.parcelService = parcelService;
        this.photoService = photoService;
        this.parcelSlots = parcelSlots;
    }

    /** Departures that still take parcels (full of passengers or not). */
    @GetMapping("/slots")
    public List<SlotResponse> openSlots(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return parcelSlots.openSlots(from, to).stream().map(SlotResponse::from).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ParcelResponse create(@Valid @RequestBody CreateParcelRequest request,
                                 @AuthenticationPrincipal AuthenticatedUser user) {
        return ParcelResponse.from(parcelService.request(user.userId(), request.slotId(), request.toDetails()));
    }

    @GetMapping
    public List<ParcelResponse> listOwn(@AuthenticationPrincipal AuthenticatedUser user) {
        return parcelService.listOwn(user.userId()).stream().map(ParcelResponse::from).toList();
    }

    @GetMapping("/{parcelId}")
    public ParcelResponse getOwn(@PathVariable Long parcelId, @AuthenticationPrincipal AuthenticatedUser user) {
        return ParcelResponse.from(parcelService.getOwn(parcelId, user.userId()));
    }

    @PatchMapping("/{parcelId}")
    public ParcelResponse changeStatus(@PathVariable Long parcelId,
                                       @Valid @RequestBody UpdateStatusRequest request,
                                       @AuthenticationPrincipal AuthenticatedUser user) {
        return ParcelResponse.from(parcelService.changeStatus(parcelId, user.userId(), request.status()));
    }

    /** One photo per request, sent as multipart field "photo". */
    @PostMapping(path = "/{parcelId}/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ParcelPhotoResponse addPhoto(@PathVariable Long parcelId, @RequestPart("photo") MultipartFile photo,
                                        @AuthenticationPrincipal AuthenticatedUser user) {
        if (photo.isEmpty()) {
            throw new BusinessRuleException("La foto está vacía.");
        }
        return ParcelPhotoResponse.from(photoService.add(parcelId, user.userId(), bytesOf(photo)));
    }

    /** Visible only to the owner and the company admin. Never cached by shared caches. */
    @GetMapping("/{parcelId}/photos/{photoId}")
    public ResponseEntity<byte[]> photo(@PathVariable Long parcelId, @PathVariable Long photoId,
                                        @AuthenticationPrincipal AuthenticatedUser user) {
        PhotoFile file = photoService.load(parcelId, photoId, user);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .cacheControl(CacheControl.noStore().cachePrivate())
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                .body(file.content());
    }

    private static byte[] bytesOf(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
