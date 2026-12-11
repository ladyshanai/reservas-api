package com.reservas.api.transfers.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.reservas.api.transfers.domain.ParcelPhoto;

public interface ParcelPhotoRepository extends JpaRepository<ParcelPhoto, Long> {

    Optional<ParcelPhoto> findByIdAndParcelId(Long id, Long parcelId);
}
