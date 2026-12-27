package com.reservas.api.core.company.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.tenant.CurrentTenant;
import com.reservas.api.core.company.domain.CompanySettings;
import com.reservas.api.core.company.domain.CompanySettings.BookingRules;
import com.reservas.api.core.company.repository.CompanySettingsRepository;

/** Booking rules of the current company: everyone who applies one asks here. */
@Service
public class CompanyBookingRules {

    private static final Logger log = LoggerFactory.getLogger(CompanyBookingRules.class);

    private final CompanySettingsRepository settings;
    private final CurrentTenant tenant;

    public CompanyBookingRules(CompanySettingsRepository settings, CurrentTenant tenant) {
        this.settings = settings;
        this.tenant = tenant;
    }

    @Transactional(readOnly = true)
    public BookingRules current() {
        return settings.findFirstBy().orElseGet(CompanySettings::new).rules();
    }

    @Transactional
    public BookingRules update(BookingRules rules, Long adminId) {
        CompanySettings current = settings.findFirstBy().orElseGet(CompanySettings::new);
        current.change(rules);
        settings.save(current);
        log.info("Reglas de reserva de la empresa {} cambiadas por el usuario {}: {}",
                tenant.companyId().orElseThrow(), adminId, rules);
        return rules;
    }
}
