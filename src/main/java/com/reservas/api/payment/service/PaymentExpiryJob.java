package com.reservas.api.payment.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.reservas.api.common.tenant.TenantContext;
import com.reservas.api.core.company.domain.Company;
import com.reservas.api.core.company.repository.CompanyRepository;

/**
 * Expires unpaid bookings whose time ran out, for every company, suspended ones included. Each booking goes in its own
 * transaction: one that fails (e.g. paid at that very moment) does not stop the others, nor does a whole company.
 */
@Component
public class PaymentExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(PaymentExpiryJob.class);

    private final CompanyRepository companies;
    private final TenantContext tenantContext;
    private final PaymentService payments;

    public PaymentExpiryJob(CompanyRepository companies, TenantContext tenantContext, PaymentService payments) {
        this.companies = companies;
        this.tenantContext = tenantContext;
        this.payments = payments;
    }

    @Scheduled(cron = "${app.payments.expiry-cron}", zone = "${app.time-zone}")
    public void run() {
        for (Company company : companies.findAll()) {
            try {
                int expired = tenantContext.runAs(company.getId(), this::expireCurrentCompany);
                tenantContext.runAs(company.getId(), () -> {
                    payments.askAgain();
                    return null;
                });
                if (expired > 0) {
                    log.info("Reservas vencidas sin pagar en {}: {}", company.getSlug(), expired);
                }
            } catch (RuntimeException e) {
                log.error("Error venciendo reservas sin pagar de {}", company.getSlug(), e);
            }
        }
    }

    /** Expires the overdue bookings of the current company. Returns how many expired. */
    public int expireCurrentCompany() {
        int expired = 0;
        for (Long bookingId : payments.overdueBookingIds()) {
            try {
                if (payments.expireIfOverdue(bookingId)) {
                    expired++;
                }
            } catch (RuntimeException e) {
                log.warn("No se pudo vencer la reserva {}: {}", bookingId, e.getMessage());
            }
        }
        return expired;
    }
}
