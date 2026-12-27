package com.reservas.api.transfers.parcel.web.dto;

import com.reservas.api.transfers.parcel.domain.ParcelPhoto;

public record ParcelPhotoResponse(String contentType, int sizeBytes) {

    public static ParcelPhotoResponse from(ParcelPhoto photo) {
        return new ParcelPhotoResponse(photo.getContentType(), photo.getSizeBytes());
    }
}
