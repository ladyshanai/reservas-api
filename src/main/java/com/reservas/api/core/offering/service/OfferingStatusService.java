package com.reservas.api.core.offering.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.exception.ConflictException;
import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.core.booking.domain.BookingStatus;
import com.reservas.api.core.booking.repository.BookingRepository;
import com.reservas.api.core.booking.repository.OfferingBookings;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.offering.domain.OfferingStatus;
import com.reservas.api.core.offering.repository.OfferingRepository;
import com.reservas.api.core.slot.service.SlotGenerationService;

/**
 * The company turns its services on and off. A service always closes before it is disabled, and it is disabled only
 * once nobody is waiting for anything: neither a trip nor their money. Nothing is ever deleted.
 */
@Service
public class OfferingStatusService {

    private static final Logger log = LoggerFactory.getLogger(OfferingStatusService.class);

    private final OfferingRepository offerings;
    private final OfferingAccess access;
    private final BookingRepository bookings;
    private final OfferingRefunds refunds;
    private final SlotGenerationService generation;
    private final ScheduleRules scheduleRules;
    private final Clock clock;

    public OfferingStatusService(OfferingRepository offerings, OfferingAccess access, BookingRepository bookings,
                                 OfferingRefunds refunds, SlotGenerationService generation,
                                 ScheduleRules scheduleRules, Clock clock) {
        this.offerings = offerings;
        this.access = access;
        this.bookings = bookings;
        this.refunds = refunds;
        this.generation = generation;
        this.scheduleRules = scheduleRules;
        this.clock = clock;
    }

    /** Every service of the company, also the disabled ones, with what each one still has to finish. */
    @Transactional(readOnly = true)
    public List<ManagedOffering> list() {
        PendingWork work = pendingWork();
        return offerings.findAllByOrderByName().stream().map(offering -> managed(offering, work)).toList();
    }

    @Transactional(readOnly = true)
    public ManagedOffering get(Long offeringId) {
        return managed(offerings.findById(offeringId)
                .orElseThrow(() -> new NotFoundException("El servicio no existe.")), pendingWork());
    }

    /** Asking for the status it already has changes nothing. */
    @Transactional
    public ManagedOffering changeStatus(Long offeringId, OfferingStatus newStatus, Long adminId) {
        Offering offering = access.lock(offerings.findById(offeringId)
                .orElseThrow(() -> new NotFoundException("El servicio no existe.")));
        OfferingStatus oldStatus = offering.getStatus();
        if (oldStatus != newStatus) {
            switch (newStatus) {
                case ENABLED -> enable(offering);
                case CLOSING -> close(offering);
                case DISABLED -> disable(offering);
            }
            log.info("Servicio {} de la empresa {}: pasó de {} a {} por el usuario {}.", offering.getId(),
                    offering.getCompanyId(), oldStatus, newStatus, adminId);
        }
        return managed(offering, pendingWork());
    }

    /**
     * Money that must be given back turned up: a disabled service goes back to closing, so the panel can refund it.
     * Call it in the transaction that records the payment, before that: disabling it meanwhile waits.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void reopenForRefund(Offering offering) {
        if (!access.lock(offering).isOperational()) {
            offering.startClosing();
            log.warn("Servicio {} de la empresa {}: vuelve a estar en cierre porque hay un pago para devolver.",
                    offering.getId(), offering.getCompanyId());
        }
    }

    private void enable(Offering offering) {
        if (offering.getBaseOffering() != null && !access.lock(offering.getBaseOffering()).isEnabled()) {
            throw new BusinessRuleException("Este servicio usa las salidas de «"
                    + offering.getBaseOffering().getName() + "»: habilitá primero ese.");
        }
        offering.enable();
        // The days that passed while it was off have no slots yet.
        generation.generateForCurrentCompany();
    }

    private void close(Offering offering) {
        if (!offering.isOperational()) {
            throw new BusinessRuleException("El servicio ya está deshabilitado.");
        }
        List<Offering> dependents = offerings.findByBaseOfferingIdAndStatusNotOrderByName(offering.getId(),
                OfferingStatus.DISABLED);
        if (!dependents.isEmpty()) {
            throw new ConflictException("«" + dependents.getFirst().getName()
                    + "» usa las salidas de este servicio: deshabilitá primero ese.");
        }
        offering.startClosing();
    }

    private void disable(Offering offering) {
        offering.disable();
        ManagedOffering managed = managed(offering, pendingWork());
        if (managed.unfinishedBookings() > 0 || managed.owedRefunds() > 0) {
            throw new ConflictException("El servicio todavía tiene reservas sin terminar o dinero para devolver.",
                    Map.of("unfinishedBookings", managed.unfinishedBookings(), "owedRefunds", managed.owedRefunds()));
        }
    }

    private PendingWork pendingWork() {
        return new PendingWork(
                bookings.countUnfinishedByOffering(BookingStatus.active(), LocalDate.now(clock)).stream()
                        .collect(Collectors.toMap(OfferingBookings::offeringId,
                                OfferingBookings::bookings)),
                refunds.owed(), refunds.cancelledAndPaid());
    }

    private ManagedOffering managed(Offering offering, PendingWork work) {
        Long id = offering.getId();
        return new ManagedOffering(offering,
                scheduleRules.baseCodeOf(offering).flatMap(offerings::findByCode).orElse(null),
                work.unfinished().getOrDefault(id, 0L), work.owed().getOrDefault(id, 0L),
                work.cancelledAndPaid().getOrDefault(id, 0L));
    }

    private record PendingWork(Map<Long, Long> unfinished, Map<Long, Long> owed, Map<Long, Long> cancelledAndPaid) {
    }

    /**
     * @param shareable          the service whose departures it can travel on, if the company wants; null if none
     * @param unfinishedBookings it cannot be disabled with any
     * @param owedRefunds        payments that must be given back: it cannot be disabled with any
     * @param cancelledAndPaid   cancelled bookings paid online and not refunded: the company decides, only a warning
     */
    public record ManagedOffering(Offering offering, @Nullable Offering shareable, long unfinishedBookings,
                                  long owedRefunds, long cancelledAndPaid) {
    }
}
