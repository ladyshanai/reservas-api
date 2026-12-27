package com.reservas.api.core.company.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.reservas.api.common.exception.BusinessRuleException;
import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.common.storage.FileStorage;
import com.reservas.api.common.storage.ImageSanitizer;
import com.reservas.api.common.storage.ImageSanitizer.SanitizedImage;
import com.reservas.api.common.storage.TransactionalFiles;
import com.reservas.api.common.tenant.CurrentTenant;
import com.reservas.api.core.company.domain.BrandColors;
import com.reservas.api.core.company.domain.Company;
import com.reservas.api.core.company.repository.CompanyRepository;

/** Name, colors and logo of a company. Always the current one, never one from the request. */
@Service
public class CompanyBrandService {

    private static final Logger log = LoggerFactory.getLogger(CompanyBrandService.class);

    private static final int MAX_LOGO_BYTES = 2 * 1024 * 1024;
    /** Enough for the receipt, where it is shown the biggest. */
    private static final int LOGO_SIDE = 512;

    private final CompanyRepository companies;
    private final CurrentTenant tenant;
    private final ImageSanitizer sanitizer;
    private final FileStorage storage;
    private final TransactionalFiles files;

    public CompanyBrandService(CompanyRepository companies, CurrentTenant tenant, ImageSanitizer sanitizer,
                               FileStorage storage, TransactionalFiles files) {
        this.companies = companies;
        this.tenant = tenant;
        this.sanitizer = sanitizer;
        this.storage = storage;
        this.files = files;
    }

    @Transactional(readOnly = true)
    public Company current() {
        return companies.findById(companyId()).orElseThrow();
    }

    @Transactional
    public Company update(String name, BrandColors colors, Long adminId) {
        Company company = lockCurrent();
        company.changeBrand(name, colors);
        log.info("Marca de la empresa {} cambiada por el usuario {}.", company.getId(), adminId);
        return company;
    }

    @Transactional
    public Company changeLogo(byte[] content, Long adminId) {
        if (content.length > MAX_LOGO_BYTES) {
            throw new BusinessRuleException("El logo admite hasta 2 MB.");
        }
        SanitizedImage image = sanitizer.sanitize(content, LOGO_SIDE);
        return replaceLogo(files.save(image.content(), image.extension()), adminId);
    }

    @Transactional
    public Company removeLogo(Long adminId) {
        return replaceLogo(null, adminId);
    }

    @Transactional(readOnly = true)
    public Logo logo() {
        String key = current().getLogoKey();
        if (key == null) {
            throw new NotFoundException("La empresa no tiene logo.");
        }
        return new Logo(key, storage.load(key));
    }

    private Company replaceLogo(@Nullable String newKey, Long adminId) {
        Company company = lockCurrent();
        String oldKey = company.getLogoKey();
        company.changeLogo(newKey);
        if (oldKey != null) {
            files.delete(oldKey);
        }
        log.info("Logo de la empresa {} {} por el usuario {}.", company.getId(),
                newKey == null ? "quitado" : "cambiado", adminId);
        return company;
    }

    private Company lockCurrent() {
        return companies.findByIdForUpdate(companyId()).orElseThrow();
    }

    private Long companyId() {
        return tenant.companyId().orElseThrow();
    }

    /** @param key also tells one logo from the next one: it changes with each upload */
    public record Logo(String key, byte[] content) {
    }
}
