package com.reservas.api.transfers.parcel.service;

import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.common.storage.FileStorage;
import com.reservas.api.common.storage.ImageSanitizer;
import com.reservas.api.common.storage.ImageSanitizer.SanitizedImage;
import com.reservas.api.common.storage.TransactionalFiles;
import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.bookingaccess.service.BookingAccesses;
import com.reservas.api.transfers.parcel.domain.Parcel;
import com.reservas.api.transfers.parcel.domain.ParcelPhoto;
import com.reservas.api.transfers.parcel.repository.ParcelPhotoRepository;
import com.reservas.api.transfers.parcel.repository.ParcelRepository;

/**
 * Upload and download of parcel photos.
 * The customer uploads from a browser that may manage the booking; only the company admin can see them.
 */
@Service
public class ParcelPhotoService {

    private final BookingAccesses accesses;
    private final ParcelRepository parcels;
    private final ParcelPhotoRepository photos;
    private final ImageSanitizer sanitizer;
    private final FileStorage storage;
    private final TransactionalFiles files;

    public ParcelPhotoService(BookingAccesses accesses, ParcelRepository parcels, ParcelPhotoRepository photos,
                              ImageSanitizer sanitizer, FileStorage storage, TransactionalFiles files) {
        this.accesses = accesses;
        this.parcels = parcels;
        this.photos = photos;
        this.sanitizer = sanitizer;
        this.storage = storage;
        this.files = files;
    }

    @Transactional
    public ParcelPhoto add(String code, @Nullable String browserKey, byte[] content) {
        Booking booking = accesses.require(code, browserKey);
        Parcel parcel = parcels.findByBookingIdForUpdate(booking.getId())
                .orElseThrow(() -> new NotFoundException("La reserva no es un envío de paquete."));
        parcel.requireCanAddPhoto();

        SanitizedImage image = sanitizer.sanitize(content);
        String key = files.save(image.content(), image.extension());
        return photos.save(new ParcelPhoto(parcel, key, image.contentType(), image.content().length));
    }

    /** Admin only (the route is under /admin). */
    @Transactional(readOnly = true)
    public PhotoFile load(Long parcelId, Long photoId) {
        ParcelPhoto photo = photos.findByIdAndParcelId(photoId, parcelId)
                .orElseThrow(() -> new NotFoundException("La foto no existe."));
        return new PhotoFile(storage.load(photo.getStorageKey()), photo.getContentType());
    }

    public record PhotoFile(byte[] content, String contentType) {
    }
}
