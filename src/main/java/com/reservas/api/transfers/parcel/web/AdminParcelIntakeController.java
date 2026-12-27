package com.reservas.api.transfers.parcel.web;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.core.offering.web.RequiresOffering;
import com.reservas.api.transfers.parcel.service.AdminParcelIntakeService;
import com.reservas.api.transfers.shared.TransferOfferings;

/** Admin only: protected by the /api/v1/admin/** rule in SecurityConfig. */
@RestController
@RequiresOffering(TransferOfferings.PARCEL)
@RequestMapping("/api/v1/admin/slots/{slotId}/parcel-closure")
public class AdminParcelIntakeController {

    private final AdminParcelIntakeService intakeService;

    public AdminParcelIntakeController(AdminParcelIntakeService intakeService) {
        this.intakeService = intakeService;
    }

    /** "No se aceptan más paquetes" on this departure. */
    @PutMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void close(@PathVariable Long slotId) {
        intakeService.close(slotId);
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reopen(@PathVariable Long slotId) {
        intakeService.reopen(slotId);
    }
}
