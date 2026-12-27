package com.reservas.api.transfers.doortodoor.web;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.common.web.IdempotencyKey;
import com.reservas.api.common.web.PublicApi;
import com.reservas.api.core.offering.web.RequiresOffering;
import com.reservas.api.transfers.doortodoor.service.DoorToDoorBookingService;
import com.reservas.api.transfers.doortodoor.web.dto.CreateDoorToDoorBookingRequest;
import com.reservas.api.transfers.shared.TransferOfferings;
import com.reservas.api.transfers.shared.web.OnlineBookingRequests;
import com.reservas.api.transfers.shared.web.dto.CustomerBookingResponse;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

/** Customers book seats on a departure, without an account. */
@RestController
@RequestMapping(PublicApi.BASE)
public class PublicDoorToDoorController {

    private final DoorToDoorBookingService doorToDoor;
    private final OnlineBookingRequests onlineBookings;

    public PublicDoorToDoorController(DoorToDoorBookingService doorToDoor, OnlineBookingRequests onlineBookings) {
        this.doorToDoor = doorToDoor;
        this.onlineBookings = onlineBookings;
    }

    @PostMapping("/bookings")
    @RequiresOffering(TransferOfferings.DOOR_TO_DOOR)
    @ResponseStatus(HttpStatus.CREATED)
    public CustomerBookingResponse bookDoorToDoor(
            @Valid @RequestBody CreateDoorToDoorBookingRequest request,
            @RequestHeader(name = IdempotencyKey.HEADER, required = false) UUID requestId, HttpServletRequest http,
            HttpServletResponse response) {
        return onlineBookings.book(request.customer(), requestId, http, response,
                booking -> doorToDoor.book(booking, request.toCommand(), request.paymentMethod()));
    }
}
