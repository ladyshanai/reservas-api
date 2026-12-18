package com.reservas.api.core.company.web;

import java.time.Duration;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.core.company.service.PublicCompanyService;
import com.reservas.api.core.company.web.dto.PublicCompanyResponse;

/** Open to everyone (see SecurityConfig): read only, no personal data. */
@RestController
public class PublicCompanyController {

    /** Prices and schedules change rarely; a short cache spares the database on every visit. */
    private static final CacheControl CACHE = CacheControl.maxAge(Duration.ofMinutes(1)).cachePublic();

    private final PublicCompanyService publicCompanies;

    public PublicCompanyController(PublicCompanyService publicCompanies) {
        this.publicCompanies = publicCompanies;
    }

    /** The company comes from {slug}, resolved by PublicCompanyTenantInterceptor. */
    @GetMapping("/api/v1/public/companies/{slug}")
    public ResponseEntity<PublicCompanyResponse> get() {
        return ResponseEntity.ok().cacheControl(CACHE).body(PublicCompanyResponse.from(publicCompanies.current()));
    }
}
