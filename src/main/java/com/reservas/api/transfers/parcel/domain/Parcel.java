package com.reservas.api.transfers.parcel.domain;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.hibernate.annotations.BatchSize;

import com.reservas.api.common.domain.PhoneNumber;
import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.persistence.TenantEntity;
import com.reservas.api.core.booking.domain.Booking;
import com.reservas.api.core.booking.domain.BookingStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

/** Parcel data of a booking: what travels, who hands it over and who receives it. */
@Entity
@Table(name = "parcel")
public class Parcel extends TenantEntity {

    public static final int MAX_PHOTOS = 5;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_id", nullable = false, updatable = false)
    private Booking booking;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ParcelType type;

    @Column(name = "origin_address", nullable = false, length = 200)
    private String originAddress;

    @Column(name = "destination_address", nullable = false, length = 200)
    private String destinationAddress;

    @Column(nullable = false, length = 500)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ParcelSize size;

    @Column(name = "cash_envelope", nullable = false)
    private boolean cashEnvelope;

    @Column(name = "declared_amount", precision = 12, scale = 2)
    private BigDecimal declaredAmount;

    @Column(name = "sender_name", nullable = false, length = 100)
    private String senderName;

    @Column(name = "sender_phone", nullable = false, length = 15)
    private String senderPhone;

    @Column(name = "recipient_name", nullable = false, length = 100)
    private String recipientName;

    @Column(name = "recipient_phone", nullable = false, length = 15)
    private String recipientPhone;

    @OneToMany(mappedBy = "parcel")
    @OrderBy("id")
    @BatchSize(size = 50)
    private List<ParcelPhoto> photos = new ArrayList<>();

    protected Parcel() {
        // required by JPA
    }

    public Parcel(Booking booking, ParcelDetails details) {
        Objects.requireNonNull(details, "details");
        if (details.cashEnvelope() && (details.declaredAmount() == null || details.declaredAmount().signum() <= 0)) {
            throw new BusinessRuleException("Un sobre con dinero debe indicar el monto declarado.");
        }
        if (!details.cashEnvelope() && details.declaredAmount() != null) {
            throw new BusinessRuleException("El monto declarado solo corresponde a sobres con dinero.");
        }
        this.booking = Objects.requireNonNull(booking, "booking");
        this.type = Objects.requireNonNull(details.type(), "type");
        this.originAddress = details.originAddress().trim();
        this.destinationAddress = details.destinationAddress().trim();
        this.description = details.description().trim();
        this.size = Objects.requireNonNull(details.size(), "size");
        this.cashEnvelope = details.cashEnvelope();
        this.declaredAmount = details.declaredAmount();
        this.senderName = details.senderName().trim();
        this.senderPhone = PhoneNumber.normalize(details.senderPhone());
        this.recipientName = details.recipientName().trim();
        this.recipientPhone = PhoneNumber.normalize(details.recipientPhone());
    }

    /** Photos can only be added while Carlos has not quoted yet, and up to {@link #MAX_PHOTOS}. */
    public void requireCanAddPhoto() {
        if (booking.getStatus() != BookingStatus.REQUESTED) {
            throw new BusinessRuleException("Solo se pueden agregar fotos mientras la solicitud está pendiente.");
        }
        if (photos.size() >= MAX_PHOTOS) {
            throw new BusinessRuleException("Se pueden subir hasta " + MAX_PHOTOS + " fotos por paquete.");
        }
    }

    public Booking getBooking() { return booking; }
    public ParcelType getType() { return type; }
    public String getOriginAddress() { return originAddress; }
    public String getDestinationAddress() { return destinationAddress; }
    public String getDescription() { return description; }
    public ParcelSize getSize() { return size; }
    public boolean isCashEnvelope() { return cashEnvelope; }
    public BigDecimal getDeclaredAmount() { return declaredAmount; }
    public String getSenderName() { return senderName; }
    public String getSenderPhone() { return senderPhone; }
    public String getRecipientName() { return recipientName; }
    public String getRecipientPhone() { return recipientPhone; }
    public List<ParcelPhoto> getPhotos() { return List.copyOf(photos); }

    /** Parcel data sent by the customer, already validated by the web layer. */
    public record ParcelDetails(ParcelType type, String originAddress, String destinationAddress,
                                String description, ParcelSize size, boolean cashEnvelope,
                                BigDecimal declaredAmount, String senderName, String senderPhone,
                                String recipientName, String recipientPhone) {
    }
}
