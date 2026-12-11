package com.reservas.api.transfers.web.dto;

import com.reservas.api.transfers.domain.ParcelPhoto;

public record ParcelPhotoResponse(Long id, String contentType, int sizeBytes) {

    public static ParcelPhotoResponse from(ParcelPhoto photo) {
        return new ParcelPhotoResponse(photo.getId(), photo.getContentType(), photo.getSizeBytes());
    }
}
