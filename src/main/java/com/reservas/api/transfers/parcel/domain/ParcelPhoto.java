package com.reservas.api.transfers.parcel.domain;

import java.time.Instant;
import java.util.Objects;

import com.reservas.api.common.persistence.TenantEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Reference to a stored photo of a parcel. The file itself lives in the file storage. */
@Entity
@Table(name = "parcel_photo")
public class ParcelPhoto extends TenantEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "parcel_id", nullable = false, updatable = false)
    private Parcel parcel;

    @Column(name = "storage_key", nullable = false, length = 64, updatable = false)
    private String storageKey;

    @Column(name = "content_type", nullable = false, length = 20, updatable = false)
    private String contentType;

    @Column(name = "size_bytes", nullable = false, updatable = false)
    private int sizeBytes;

    @Column(name = "created_at", nullable = false, updatable = false, insertable = false)
    private Instant createdAt;

    protected ParcelPhoto() {
        // required by JPA
    }

    public ParcelPhoto(Parcel parcel, String storageKey, String contentType, int sizeBytes) {
        this.parcel = Objects.requireNonNull(parcel, "parcel");
        this.storageKey = Objects.requireNonNull(storageKey, "storageKey");
        this.contentType = Objects.requireNonNull(contentType, "contentType");
        this.sizeBytes = sizeBytes;
    }

    public Parcel getParcel() { return parcel; }
    public String getStorageKey() { return storageKey; }
    public String getContentType() { return contentType; }
    public int getSizeBytes() { return sizeBytes; }
    public Instant getCreatedAt() { return createdAt; }
}
