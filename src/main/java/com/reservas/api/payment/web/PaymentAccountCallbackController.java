package com.reservas.api.payment.web;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.common.web.CompanyAddress;
import com.reservas.api.common.web.PublicApi;
import com.reservas.api.core.company.domain.Company;
import com.reservas.api.core.company.repository.CompanyRepository;
import com.reservas.api.payment.service.PaymentAccountConnection;

/**
 * The only address the provider knows to bring an admin back, whatever their company. It does nothing but send them on
 * to the panel of their company, which finishes with their session. The answer goes after the "#", so it reaches no log.
 */
@RestController
public class PaymentAccountCallbackController {

    private static final String PANEL = "/admin/configuracion/pagos#";

    private final CompanyRepository companies;
    private final CompanyAddress addresses;

    public PaymentAccountCallbackController(CompanyRepository companies, CompanyAddress addresses) {
        this.companies = companies;
        this.addresses = addresses;
    }

    /** Never to an address that came in the request: only to a company that exists, or to the main website. */
    @GetMapping(PublicApi.PAYMENT_ACCOUNT_CALLBACK)
    public ResponseEntity<Void> back(@RequestParam(defaultValue = "") String state,
                                     @RequestParam(defaultValue = "") String code) {
        String website = companies.findBySlugAndActiveTrue(PaymentAccountConnection.websiteOf(state))
                .map(Company::getSlug).map(addresses::webOf).orElseGet(addresses::mainWeb);
        String answer = code.isEmpty() ? "conexion=cancelada" : "autorizacion=" + encode(code) + "&estado=" + encode(state);
        return ResponseEntity.status(HttpStatus.SEE_OTHER).location(URI.create(website + PANEL + answer))
                .cacheControl(CacheControl.noStore()).header("Referrer-Policy", "no-referrer").build();
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
