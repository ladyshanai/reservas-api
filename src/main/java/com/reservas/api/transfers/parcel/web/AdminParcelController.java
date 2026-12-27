package com.reservas.api.transfers.parcel.web;

import java.util.List;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.core.offering.web.RequiresOffering;
import com.reservas.api.transfers.parcel.service.AdminParcelService;
import com.reservas.api.transfers.parcel.service.ParcelPhotoService;
import com.reservas.api.transfers.parcel.service.ParcelPhotoService.PhotoFile;
import com.reservas.api.transfers.parcel.web.dto.AdminParcelResponse;
import com.reservas.api.transfers.parcel.web.dto.QuoteParcelRequest;
import com.reservas.api.transfers.shared.TransferOfferings;
import com.reservas.api.transfers.shared.web.dto.UpdateStatusRequest;

import jakarta.validation.Valid;

/** Admin only: protected by the /api/v1/admin/** rule in SecurityConfig. */
@RestController
@RequiresOffering(TransferOfferings.PARCEL)
@RequestMapping("/api/v1/admin/parcels")
public class AdminParcelController {

    private final AdminParcelService parcelService;
    private final ParcelPhotoService photoService;

    public AdminParcelController(AdminParcelService parcelService, ParcelPhotoService photoService) {
        this.parcelService = parcelService;
        this.photoService = photoService;
    }

    @GetMapping
    public List<AdminParcelResponse> list(@RequestParam(required = false) BookingStatus status) {
        return parcelService.list(status).stream().map(AdminParcelResponse::from).toList();
    }

    @GetMapping("/{parcelId}")
    public AdminParcelResponse get(@PathVariable Long parcelId) {
        return AdminParcelResponse.from(parcelService.get(parcelId));
    }

    @PutMapping("/{parcelId}/quote")
    public AdminParcelResponse quote(@PathVariable Long parcelId, @Valid @RequestBody QuoteParcelRequest request) {
        return AdminParcelResponse.from(parcelService.quote(parcelId, request.price()));
    }

    @PatchMapping("/{parcelId}")
    public AdminParcelResponse changeStatus(@PathVariable Long parcelId,
                                            @Valid @RequestBody UpdateStatusRequest request) {
        return AdminParcelResponse.from(parcelService.changeStatus(parcelId, request.status()));
    }

    /** Photos the customer uploaded. Never cached by shared caches. */
    @GetMapping("/{parcelId}/photos/{photoId}")
    public ResponseEntity<byte[]> photo(@PathVariable Long parcelId, @PathVariable Long photoId) {
        PhotoFile file = photoService.load(parcelId, photoId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .cacheControl(CacheControl.noStore().cachePrivate())
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                .body(file.content());
    }
}
