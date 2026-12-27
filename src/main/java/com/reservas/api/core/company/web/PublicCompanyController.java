package com.reservas.api.core.company.web;

import java.time.Duration;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.core.company.service.CompanyBrandService;
import com.reservas.api.core.company.service.CompanyBrandService.Logo;
import com.reservas.api.core.company.service.PublicCompanyService;
import com.reservas.api.core.company.web.dto.PublicCompanyResponse;

/** Open to everyone (see SecurityConfig): read only, no personal data. */
@RestController
public class PublicCompanyController {

    /** Prices and schedules change rarely; a short cache spares the database on every visit. */
    private static final CacheControl CACHE = CacheControl.maxAge(Duration.ofMinutes(1)).cachePublic();

    /** The address changes with each logo, so an image never gets old. */
    private static final CacheControl LOGO_CACHE = CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable();

    private final PublicCompanyService publicCompanies;
    private final CompanyBrandService brand;

    public PublicCompanyController(PublicCompanyService publicCompanies, CompanyBrandService brand) {
        this.publicCompanies = publicCompanies;
        this.brand = brand;
    }

    /** The company comes from {slug}, resolved by PublicCompanyTenantInterceptor. */
    @GetMapping("/api/v1/public/companies/{slug}")
    public ResponseEntity<PublicCompanyResponse> get() {
        return ResponseEntity.ok().cacheControl(CACHE).body(PublicCompanyResponse.from(publicCompanies.current()));
    }

    /** @param version from the address the company answers with; any other one gets the current logo for a minute */
    @GetMapping(CompanyLogoUrl.PATH)
    public ResponseEntity<byte[]> logo(@RequestParam(name = "v", required = false) String version) {
        Logo logo = brand.logo();
        return ResponseEntity.ok()
                .cacheControl(logo.key().equals(version) ? LOGO_CACHE : CACHE)
                .contentType(MediaTypeFactory.getMediaType(logo.key()).orElseThrow())
                .body(logo.content());
    }
}
