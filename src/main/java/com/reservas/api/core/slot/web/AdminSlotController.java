package com.reservas.api.core.slot.web;

import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.core.slot.domain.SlotStatus;
import com.reservas.api.core.slot.service.AdminSlotService;
import com.reservas.api.core.slot.web.dto.SlotCancellationResponse;
import com.reservas.api.core.slot.web.dto.UpdateSlotStatusRequest;

import jakarta.validation.Valid;

/** Admin only: protected by the /api/v1/admin/** rule in SecurityConfig. */
@RestController
public class AdminSlotController {

    private final AdminSlotService slotService;

    public AdminSlotController(AdminSlotService slotService) {
        this.slotService = slotService;
    }

    /** Only cancellation is supported: {"status":"CANCELLED"}. */
    @PatchMapping("/api/v1/admin/slots/{slotId}")
    public SlotCancellationResponse changeStatus(@PathVariable Long slotId,
                                                 @Valid @RequestBody UpdateSlotStatusRequest request) {
        if (request.status() != SlotStatus.CANCELLED) {
            throw new BusinessRuleException("Solo se puede cancelar la salida.");
        }
        return SlotCancellationResponse.from(slotService.cancel(slotId));
    }
}
