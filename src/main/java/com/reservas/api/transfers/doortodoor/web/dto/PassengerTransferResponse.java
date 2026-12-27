package com.reservas.api.transfers.doortodoor.web.dto;

import com.reservas.api.transfers.doortodoor.domain.PassengerTransfer;

/** Where a door-to-door passenger is picked up and dropped off. */
public record PassengerTransferResponse(String originAddress, String destinationAddress, String flightCode) {

    public static PassengerTransferResponse from(PassengerTransfer transfer) {
        return new PassengerTransferResponse(transfer.getOriginAddress(), transfer.getDestinationAddress(),
                transfer.getFlightCode());
    }
}
