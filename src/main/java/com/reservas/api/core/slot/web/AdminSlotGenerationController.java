package com.reservas.api.core.slot.web;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.core.slot.service.SlotGenerationService;
import com.reservas.api.core.slot.web.dto.SlotGenerationResponse;

/** Lets the administrator run slot generation on demand (it also runs daily). */
@RestController
public class AdminSlotGenerationController {

    private final SlotGenerationService generation;

    public AdminSlotGenerationController(SlotGenerationService generation) {
        this.generation = generation;
    }

    @PostMapping("/api/v1/admin/slot-generations")
    @ResponseStatus(HttpStatus.CREATED)
    public SlotGenerationResponse generate() {
        return new SlotGenerationResponse(generation.generateForCurrentCompany());
    }
}
