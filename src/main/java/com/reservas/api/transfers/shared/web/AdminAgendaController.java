package com.reservas.api.transfers.shared.web;

import java.time.LocalDate;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.transfers.shared.service.AgendaService;
import com.reservas.api.transfers.shared.web.dto.AgendaResponse;

/** Admin only: protected by the /api/v1/admin/** rule in SecurityConfig. */
@RestController
public class AdminAgendaController {

    private final AgendaService agendaService;

    public AdminAgendaController(AgendaService agendaService) {
        this.agendaService = agendaService;
    }

    @GetMapping("/api/v1/admin/agenda")
    public AgendaResponse dayAgenda(@RequestParam LocalDate date) {
        return agendaService.dayAgenda(date);
    }
}
