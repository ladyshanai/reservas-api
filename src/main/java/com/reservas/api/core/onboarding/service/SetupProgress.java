package com.reservas.api.core.onboarding.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.tenant.CurrentTenant;
import com.reservas.api.core.company.domain.Company;
import com.reservas.api.core.company.domain.CompanyImage;
import com.reservas.api.core.company.domain.PaymentMethod;
import com.reservas.api.core.company.repository.CompanyPaymentMethodRepository;
import com.reservas.api.core.company.repository.CompanyRepository;
import com.reservas.api.core.company.service.CompanyPaymentMethods;
import com.reservas.api.core.offering.domain.OfferingStatus;
import com.reservas.api.core.offering.repository.OfferingRepository;
import com.reservas.api.core.offering.repository.OfferingScheduleRepository;
import com.reservas.api.core.rate.repository.RateRepository;
import com.reservas.api.core.route.repository.RouteRepository;

/** What a new company still has to load before it can take bookings. Nothing is stored: the data itself tells. */
@Service
public class SetupProgress {

    private final CompanyRepository companies;
    private final RouteRepository routes;
    private final OfferingRepository offerings;
    private final OfferingScheduleRepository schedules;
    private final RateRepository rates;
    private final CompanyPaymentMethodRepository paymentMethods;
    private final CompanyPaymentMethods methods;
    private final CurrentTenant tenant;

    public SetupProgress(CompanyRepository companies, RouteRepository routes, OfferingRepository offerings,
                         OfferingScheduleRepository schedules, RateRepository rates,
                         CompanyPaymentMethodRepository paymentMethods, CompanyPaymentMethods methods,
                         CurrentTenant tenant) {
        this.companies = companies;
        this.routes = routes;
        this.offerings = offerings;
        this.schedules = schedules;
        this.rates = rates;
        this.paymentMethods = paymentMethods;
        this.methods = methods;
        this.tenant = tenant;
    }

    @Transactional(readOnly = true)
    public Steps current() {
        Company company = companies.findById(tenant.companyId().orElseThrow()).orElseThrow();
        return new Steps(
                company.imageKey(CompanyImage.LOGO) != null || company.getPrimaryColor() != null,
                company.getWhatsapp() != null || company.getEmail() != null,
                routes.existsByActiveTrue(),
                offerings.existsByStatus(OfferingStatus.ENABLED),
                schedules.existsByActiveTrue(),
                rates.count() > 0,
                paymentMethods.count() > 0 || methods.current().isAvailable(PaymentMethod.ONLINE));
    }

    /** Each one, true when it is done. */
    public record Steps(boolean brand, boolean contact, boolean routes, boolean services, boolean schedules,
                        boolean rates, boolean payments) {
    }
}
