package com.reservas.api.transfers.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.common.storage.FileStorage;
import com.reservas.api.common.storage.ImageSanitizer;
import com.reservas.api.common.storage.ImageSanitizer.SanitizedImage;
import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.service.BookingLookup;
import com.reservas.api.transfers.domain.Parcel;
import com.reservas.api.transfers.domain.ParcelPhoto;
import com.reservas.api.transfers.repository.ParcelPhotoRepository;
import com.reservas.api.transfers.repository.ParcelRepository;
import com.reservas.api.transfers.service.CustomerBookingService.BookingAccess;

/**
 * Upload and download of parcel photos.
 * The customer uploads with the booking code and phone; only the company admin can see them.
 */
@Service
public class ParcelPhotoService {

    private final BookingLookup lookup;
    private final ParcelRepository parcels;
    private final ParcelPhotoRepository photos;
    private final ImageSanitizer sanitizer;
    private final FileStorage storage;

    public ParcelPhotoService(BookingLookup lookup, ParcelRepository parcels, ParcelPhotoRepository photos,
                              ImageSanitizer sanitizer, FileStorage storage) {
        this.lookup = lookup;
        this.parcels = parcels;
        this.photos = photos;
        this.sanitizer = sanitizer;
        this.storage = storage;
    }

    @Transactional
    public ParcelPhoto add(BookingAccess access, byte[] content) {
        Booking booking = lookup.find(access.code(), access.phone(), access.clientIp());
        Parcel parcel = parcels.findByBookingIdForUpdate(booking.getId())
                .orElseThrow(() -> new NotFoundException("La reserva no es un envío de paquete."));
        parcel.requireCanAddPhoto();

        SanitizedImage image = sanitizer.sanitize(content);
        String key = storage.save(image.content(), image.extension());
        deleteFileIfTransactionFails(key);
        return photos.save(new ParcelPhoto(parcel, key, image.contentType(), image.content().length));
    }

    /** Admin only (the route is under /admin). */
    @Transactional(readOnly = true)
    public PhotoFile load(Long parcelId, Long photoId) {
        ParcelPhoto photo = photos.findByIdAndParcelId(photoId, parcelId)
                .orElseThrow(() -> new NotFoundException("La foto no existe."));
        return new PhotoFile(storage.load(photo.getStorageKey()), photo.getContentType());
    }

    /** If the database save fails, the stored file is removed so no orphan files remain. */
    private void deleteFileIfTransactionFails(String key) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    storage.delete(key);
                }
            }
        });
    }

    public record PhotoFile(byte[] content, String contentType) {
    }
}
