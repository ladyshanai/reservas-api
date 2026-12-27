package com.reservas.api.core.slot.web;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.common.calendar.DateRange;
import com.reservas.api.common.web.PublicApi;
import com.reservas.api.common.web.dto.CalendarDayResponse;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.core.slot.service.SlotQueryService;
import com.reservas.api.core.slot.web.dto.SlotResponse;

@RestController
public class SlotController {

    private final SlotQueryService slotQuery;

    public SlotController(SlotQueryService slotQuery) {
        this.slotQuery = slotQuery;
    }

    /** Departures with free seats; with includeFull, also the full ones (they come with 0 free seats). */
    @GetMapping(PublicApi.BASE + "/offerings/{offeringId}/slots")
    public List<SlotResponse> list(@PathVariable Long offeringId,
                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                   @RequestParam(defaultValue = "false") boolean includeFull) {
        List<Slot> departures = includeFull ? slotQuery.passengerSlots(offeringId, from, to)
                : slotQuery.availableSlots(offeringId, from, to);
        return departures.stream().map(SlotResponse::from).toList();
    }

    /** Month view of the booking page: which days are AVAILABLE, FULL or CLOSED (days without service are left out). */
    @GetMapping(PublicApi.BASE + "/offerings/{offeringId}/calendar")
    public List<CalendarDayResponse> calendar(@PathVariable Long offeringId,
                                              @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                              @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return slotQuery.calendar(offeringId, new DateRange(from, to)).stream().map(CalendarDayResponse::from).toList();
    }
}
