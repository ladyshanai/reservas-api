package com.reservas.api.core.company.service;

import java.util.Set;

import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.exception.InvalidFieldException;
import com.reservas.api.common.tenant.CurrentTenant;
import com.reservas.api.core.company.domain.PaymentMethod;
import com.reservas.api.core.company.domain.PaymentMethods;
import com.reservas.api.core.company.repository.CompanyPaymentMethodRepository;
import com.reservas.api.core.company.repository.CompanyRepository;

/** Ways to pay of the current company: everyone who needs to know what customers can choose asks here. */
@Service
public class CompanyPaymentMethods {

    private static final String FIELD = "paymentMethod";

    private final CompanyPaymentMethodRepository methods;
    private final CompanyRepository companies;
    private final OnlineCollection online;
    private final CurrentTenant tenant;

    public CompanyPaymentMethods(CompanyPaymentMethodRepository methods, CompanyRepository companies,
                                 OnlineCollection online, CurrentTenant tenant) {
        this.methods = methods;
        this.companies = companies;
        this.online = online;
        this.tenant = tenant;
    }

    @Transactional(readOnly = true)
    public PaymentMethods current() {
        boolean onlineAllowed = companies.findById(tenant.companyId().orElseThrow()).orElseThrow()
                .isOnlinePaymentsAllowed()
                && online.isReady();
        return new PaymentMethods(onlineAllowed, methods.findAll());
    }

    /**
     * The method of a new booking.
     *
     * @param requested null if the customer had nothing to choose, because there was only one
     */
    @Transactional(readOnly = true)
    public PaymentMethod choose(@Nullable PaymentMethod requested) {
        Set<PaymentMethod> offered = current().offered();
        if (requested == null) {
            if (offered.size() > 1) {
                throw new InvalidFieldException(FIELD, "Elegí cómo vas a pagar.");
            }
            return offered.iterator().next();
        }
        if (!offered.contains(requested)) {
            throw new InvalidFieldException(FIELD, "Ese medio de pago ya no está disponible. Elegí otro.");
        }
        return requested;
    }
}
