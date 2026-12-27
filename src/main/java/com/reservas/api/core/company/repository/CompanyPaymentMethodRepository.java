package com.reservas.api.core.company.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.reservas.api.core.company.domain.CompanyPaymentMethod;

public interface CompanyPaymentMethodRepository extends JpaRepository<CompanyPaymentMethod, Long> {
}
