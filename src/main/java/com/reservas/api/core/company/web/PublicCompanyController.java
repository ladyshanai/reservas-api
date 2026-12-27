package com.reservas.api.core.company.web;

import java.time.Duration;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.core.company.domain.CompanyImage;
import com.reservas.api.core.company.service.CompanyImages;
import com.reservas.api.core.company.service.CompanyImages.StoredImage;
import com.reservas.api.core.company.service.PublicCompanyService;
import com.reservas.api.core.company.web.dto.PublicCompanyResponse;

/** Open to everyone (see SecurityConfig): read only, no personal data. */
@RestController
public class PublicCompanyController {

    /** Prices and schedules change rarely; a short cache spares the database on every visit. */
    private static final CacheControl CACHE = CacheControl.maxAge(Duration.ofMinutes(1)).cachePublic();

    /** The address changes with each image, so an image never gets old. */
    private static final CacheControl IMAGE_CACHE = CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable();

    private final PublicCompanyService publicCompanies;
    private final CompanyImages images;

    public PublicCompanyController(PublicCompanyService publicCompanies, CompanyImages images) {
        this.publicCompanies = publicCompanies;
        this.images = images;
    }

    /** The company comes from {slug}, resolved by PublicCompanyTenantInterceptor. */
    @GetMapping("/api/v1/public/companies/{slug}")
    public ResponseEntity<PublicCompanyResponse> get() {
        return ResponseEntity.ok().cacheControl(CACHE).body(PublicCompanyResponse.from(publicCompanies.current()));
    }

    @GetMapping(CompanyImageUrl.LOGO)
    public ResponseEntity<byte[]> logo(@RequestParam(name = "v", required = false) String version) {
        return image(CompanyImage.LOGO, version);
    }

    @GetMapping(CompanyImageUrl.COVER)
    public ResponseEntity<byte[]> cover(@RequestParam(name = "v", required = false) String version) {
        return image(CompanyImage.COVER, version);
    }

    /** @param version from the address the company answers with; any other one gets the current image for a minute */
    private ResponseEntity<byte[]> image(CompanyImage kind, String version) {
        StoredImage image = images.read(kind);
        return ResponseEntity.ok()
                .cacheControl(image.key().equals(version) ? IMAGE_CACHE : CACHE)
                .contentType(MediaTypeFactory.getMediaType(image.key()).orElseThrow())
                .body(image.content());
    }
}
