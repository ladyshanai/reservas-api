package com.reservas.api.transfers.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.common.storage.FileStorage;
import com.reservas.api.common.storage.ImageSanitizer;
import com.reservas.api.common.storage.ImageSanitizer.SanitizedImage;
import com.reservas.api.core.user.domain.Role;
import com.reservas.api.transfers.domain.Parcel;
import com.reservas.api.transfers.domain.ParcelPhoto;
import com.reservas.api.transfers.repository.ParcelPhotoRepository;
import com.reservas.api.transfers.repository.ParcelRepository;

/**
 * Upload and download of parcel photos.
 * Only the parcel owner uploads; the owner and the company admin can see them.
 * Anyone else gets 404, so the existence of a parcel is never revealed.
 */
@Service
public class ParcelPhotoService {

    private final ParcelRepository parcels;
    private final ParcelPhotoRepository photos;
    private final ImageSanitizer sanitizer;
    private final FileStorage storage;

    public ParcelPhotoService(ParcelRepository parcels, ParcelPhotoRepository photos, ImageSanitizer sanitizer,
                              FileStorage storage) {
        this.parcels = parcels;
        this.photos = photos;
        this.sanitizer = sanitizer;
        this.storage = storage;
    }

    @Transactional
    public ParcelPhoto add(Long parcelId, Long userId, byte[] content) {
        Parcel parcel = parcels.findByIdForUpdate(parcelId)
                .filter(p -> p.getBooking().getUser().getId().equals(userId))
                .orElseThrow(() -> new NotFoundException("El paquete no existe."));
        parcel.requireCanAddPhoto();

        SanitizedImage image = sanitizer.sanitize(content);
        String key = storage.save(image.content(), image.extension());
        deleteFileIfTransactionFails(key);
        return photos.save(new ParcelPhoto(parcel, key, image.contentType(), image.content().length));
    }

    @Transactional(readOnly = true)
    public PhotoFile load(Long parcelId, Long photoId, AuthenticatedUser user) {
        ParcelPhoto photo = photos.findByIdAndParcelId(photoId, parcelId)
                .orElseThrow(() -> new NotFoundException("La foto no existe."));
        boolean isAdmin = Role.ADMIN.name().equals(user.role());
        boolean isOwner = photo.getParcel().getBooking().getUser().getId().equals(user.userId());
        if (!isAdmin && !isOwner) {
            throw new NotFoundException("La foto no existe.");
        }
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
