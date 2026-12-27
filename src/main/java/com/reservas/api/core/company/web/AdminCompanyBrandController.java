package com.reservas.api.core.company.web;

import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.core.company.domain.CompanyImage;
import com.reservas.api.core.company.service.CompanyBrandService;
import com.reservas.api.core.company.service.CompanyImages;
import com.reservas.api.core.company.web.dto.CompanyProfileRequest;
import com.reservas.api.core.company.web.dto.CompanyProfileResponse;

import jakarta.validation.Valid;

/** Admin only: protected by the /api/v1/admin/** rule in SecurityConfig. */
@RestController
@RequestMapping("/api/v1/admin/company")
public class AdminCompanyBrandController {

    private final CompanyBrandService brand;
    private final CompanyImages images;

    public AdminCompanyBrandController(CompanyBrandService brand, CompanyImages images) {
        this.brand = brand;
        this.images = images;
    }

    @GetMapping("/profile")
    public CompanyProfileResponse get() {
        return CompanyProfileResponse.from(brand.current());
    }

    @PutMapping("/profile")
    public CompanyProfileResponse update(@Valid @RequestBody CompanyProfileRequest request,
                                         @AuthenticationPrincipal AuthenticatedUser admin) {
        return CompanyProfileResponse.from(brand.update(request.name(), request.toColors(), admin.userId()));
    }

    /** Multipart field "logo". */
    @PutMapping(path = "/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public CompanyProfileResponse changeLogo(@RequestPart("logo") MultipartFile logo,
                                             @AuthenticationPrincipal AuthenticatedUser admin) {
        return CompanyProfileResponse.from(
                images.change(CompanyImage.LOGO, UploadedFile.bytesOf(logo), admin.userId()));
    }

    @DeleteMapping("/logo")
    public CompanyProfileResponse removeLogo(@AuthenticationPrincipal AuthenticatedUser admin) {
        return CompanyProfileResponse.from(images.remove(CompanyImage.LOGO, admin.userId()));
    }
}
