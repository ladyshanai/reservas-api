package com.reservas.api.transfers.parcel.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.reservas.api.transfers.parcel.domain.ParcelPhoto;

public interface ParcelPhotoRepository extends JpaRepository<ParcelPhoto, Long> {

    Optional<ParcelPhoto> findByIdAndParcelId(Long id, Long parcelId);
}
