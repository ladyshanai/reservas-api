package com.reservas.api.core.company.web.dto;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;

import com.reservas.api.core.company.domain.Company;
import com.reservas.api.core.company.service.PublicCompanyService.PublicCompany;
import com.reservas.api.core.offering.domain.PricingMode;
import com.reservas.api.core.offering.service.OfferingCatalogReader.CatalogOffering;
import com.reservas.api.core.offering.service.OfferingCatalogReader.CatalogSchedule;

/**
 * Brand, catalog and published contact of a company, for visitors. No ids and no personal data.
 * whatsapp and email: null when the company does not publish them.
 */
public record PublicCompanyResponse(String slug, String name, String logoUrl, String primaryColor,
                                    String secondaryColor, String whatsapp, String email,
                                    List<PublicOffering> offerings) {

    public static PublicCompanyResponse from(PublicCompany publicCompany) {
        Company company = publicCompany.company();
        return new PublicCompanyResponse(company.getSlug(), company.getName(), company.getLogoUrl(),
                company.getPrimaryColor(), company.getSecondaryColor(), company.getWhatsapp(), company.getEmail(),
                publicCompany.offerings().stream().map(PublicOffering::from).toList());
    }

    /**
     * price: the price in force, or the lowest one ("from") when the offering has options or is quoted
     * (then it is a base price); null if no price is set yet.
     */
    public record PublicOffering(String code, String name, PricingMode pricingMode, String travelsWith,
                                 PublicPrice price, List<PublicSchedule> schedules) {

        static PublicOffering from(CatalogOffering offering) {
            PublicPrice price = offering.rate() == null ? null
                    : new PublicPrice(offering.rate().getAmount(), offering.rate().getCurrency());
            return new PublicOffering(offering.code(), offering.name(), offering.pricingMode(),
                    offering.travelsWith(), price, offering.schedules().stream().map(PublicSchedule::from).toList());
        }
    }

    public record PublicPrice(BigDecimal amount, String currency) {
    }

    /** dayOfWeek: 1 = Monday ... 7 = Sunday. departureTime null = agreed per trip. */
    public record PublicSchedule(int dayOfWeek, LocalTime departureTime, String route) {

        static PublicSchedule from(CatalogSchedule schedule) {
            return new PublicSchedule(schedule.dayOfWeek().getValue(), schedule.departureTime(), schedule.route());
        }
    }
}
