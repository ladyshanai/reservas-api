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
import com.reservas.api.core.company.service.CompanyHomeService;
import com.reservas.api.core.company.service.CompanyImages;
import com.reservas.api.core.company.web.dto.CompanyHomeRequest;
import com.reservas.api.core.company.web.dto.CompanyHomeResponse;

import jakarta.validation.Valid;

/** Admin only: protected by the /api/v1/admin/** rule in SecurityConfig. */
@RestController
@RequestMapping("/api/v1/admin/company")
public class AdminCompanyHomeController {

    private final CompanyHomeService home;
    private final CompanyImages images;

    public AdminCompanyHomeController(CompanyHomeService home, CompanyImages images) {
        this.home = home;
        this.images = images;
    }

    @GetMapping("/home")
    public CompanyHomeResponse get() {
        return CompanyHomeResponse.from(home.current());
    }

    @PutMapping("/home")
    public CompanyHomeResponse update(@Valid @RequestBody CompanyHomeRequest request,
                                      @AuthenticationPrincipal AuthenticatedUser admin) {
        return CompanyHomeResponse.from(home.update(request.tagline(), request.terms(), admin.userId()));
    }

    /** Multipart field "cover". */
    @PutMapping(path = "/cover", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public CompanyHomeResponse changeCover(@RequestPart("cover") MultipartFile cover,
                                           @AuthenticationPrincipal AuthenticatedUser admin) {
        return CompanyHomeResponse.from(
                images.change(CompanyImage.COVER, UploadedFile.bytesOf(cover), admin.userId()));
    }

    @DeleteMapping("/cover")
    public CompanyHomeResponse removeCover(@AuthenticationPrincipal AuthenticatedUser admin) {
        return CompanyHomeResponse.from(images.remove(CompanyImage.COVER, admin.userId()));
    }
}
