package com.reservas.api.transfers.shared.service;

import java.util.List;

import org.springframework.stereotype.Component;

import com.reservas.api.core.offering.domain.BusinessModule;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.offering.domain.PricingMode;
import com.reservas.api.core.offering.service.ServiceTemplates;
import com.reservas.api.transfers.shared.TransferOfferings;

/** The same three as CS Viajes y Comisiones (see V2), with parcels on departures of their own. */
@Component
public class TransferServiceTemplates implements ServiceTemplates {

    @Override
    public List<Offering> newServices() {
        return List.of(
                service(TransferOfferings.DOOR_TO_DOOR, "Puerta a puerta", PricingMode.FIXED),
                service(TransferOfferings.PARCEL, "Paquetería", PricingMode.QUOTED),
                service(TransferOfferings.EXCLUSIVE, "Viaje exclusivo", PricingMode.FIXED));
    }

    private static Offering service(String code, String name, PricingMode pricing) {
        return new Offering(code, name, BusinessModule.TRANSFERS, pricing);
    }
}
