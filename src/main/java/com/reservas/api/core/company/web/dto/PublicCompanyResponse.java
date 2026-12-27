package com.reservas.api.core.company.web.dto;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;

import com.reservas.api.core.booking.domain.ContactChannel;
import com.reservas.api.core.company.domain.Company;
import com.reservas.api.core.company.domain.PaymentMethod;
import com.reservas.api.core.company.service.PublicCompanyService.PublicCompany;
import com.reservas.api.core.company.web.CompanyImageUrl;
import com.reservas.api.core.offering.domain.PricingMode;
import com.reservas.api.core.offering.service.OfferingCatalogReader.CatalogOffering;
import com.reservas.api.core.offering.service.OfferingCatalogReader.CatalogSchedule;

/**
 * Brand, catalog and published contact of a company, for visitors. No ids and no personal data.
 * whatsapp and email: null when the company does not publish them.
 * tagline, terms, coverUrl and the description of each service: null while the company did not load them.
 * cancellationNoticeHours: how long before the departure a confirmed booking can no longer be cancelled; 0 = until it
 * leaves.
 * paymentMethods: how fixed-price bookings can be paid, never empty. Where to transfer is only told to who books.
 * messageChannels: how the company sends the booking code by itself; empty when it sends no messages.
 */
public record PublicCompanyResponse(String slug, String name, String logoUrl, String primaryColor,
                                    String secondaryColor, String whatsapp, String email,
                                    String tagline, String terms, String coverUrl,
                                    int cancellationNoticeHours, List<PaymentMethod> paymentMethods,
                                    List<ContactChannel> messageChannels,
                                    List<PublicOffering> offerings) {

    public static PublicCompanyResponse from(PublicCompany publicCompany) {
        Company company = publicCompany.company();
        return new PublicCompanyResponse(company.getSlug(), company.getName(), CompanyImageUrl.logoOf(company),
                company.getPrimaryColor(), company.getSecondaryColor(), company.getWhatsapp(), company.getEmail(),
                company.getTagline(), company.getTerms(), CompanyImageUrl.coverOf(company),
                publicCompany.cancellationNoticeHours(), publicCompany.paymentMethods(),
                publicCompany.messageChannels(),
                publicCompany.offerings().stream().map(PublicOffering::from).toList());
    }

    /**
     * windowDays: how many days ahead it can be booked. maxSeats: most seats in one booking, for services with seats.
     * price: the price in force, or the lowest one ("from") when the offering has options or is quoted
     * (then it is a base price); null if no price is set yet. priceVaries: other options or routes cost more.
     */
    public record PublicOffering(String code, String name, String description, PricingMode pricingMode,
                                 String travelsWith, int windowDays, int maxSeats, PublicPrice price,
                                 boolean priceVaries, List<PublicSchedule> schedules) {

        static PublicOffering from(CatalogOffering offering) {
            PublicPrice price = offering.rate() == null ? null
                    : new PublicPrice(offering.rate().getAmount(), offering.rate().getCurrency());
            return new PublicOffering(offering.code(), offering.name(), offering.description(),
                    offering.pricingMode(), offering.travelsWith(), offering.rules().windowDays(), offering.rules().maxSeats(), price,
                    offering.priceVaries(),
                    offering.schedules().stream().map(PublicSchedule::from).toList());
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
