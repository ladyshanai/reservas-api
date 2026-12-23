package com.reservas.api.core.company.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.core.company.service.CompanyContactService;
import com.reservas.api.core.company.web.dto.CompanyContactRequest;
import com.reservas.api.core.company.web.dto.CompanyContactResponse;

import jakarta.validation.Valid;

/** Admin only: protected by the /api/v1/admin/** rule in SecurityConfig. */
@RestController
@RequestMapping("/api/v1/admin/company/contact")
public class AdminCompanyContactController {

    private final CompanyContactService contact;

    public AdminCompanyContactController(CompanyContactService contact) {
        this.contact = contact;
    }

    @GetMapping
    public CompanyContactResponse get() {
        return CompanyContactResponse.from(contact.current());
    }

    @PutMapping
    public CompanyContactResponse update(@Valid @RequestBody CompanyContactRequest request) {
        return CompanyContactResponse.from(contact.update(request.whatsapp(), request.email()));
    }
}
