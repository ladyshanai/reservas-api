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
import com.reservas.api.core.company.domain.Company;
import com.reservas.api.core.company.domain.CompanyImage;
import com.reservas.api.core.company.repository.CompanyRepository;

/** The images of the current company, never of one from the request. What is stored is always a re-encoded copy. */
@Service
public class CompanyImages {

    private static final Logger log = LoggerFactory.getLogger(CompanyImages.class);

    private static final int BYTES_PER_MB = 1024 * 1024;
    private static final int MAX_LOGO_MB = 2;
    /** Enough for the receipt, where it is shown the biggest. */
    private static final int LOGO_SIDE = 512;
    private static final int MAX_COVER_MB = 5;
    /** Twice what it takes up on a computer, for screens with more pixels. */
    private static final int COVER_SIDE = 1280;

    private final CompanyRepository companies;
    private final CurrentTenant tenant;
    private final ImageSanitizer sanitizer;
    private final FileStorage storage;
    private final TransactionalFiles files;

    public CompanyImages(CompanyRepository companies, CurrentTenant tenant, ImageSanitizer sanitizer,
                         FileStorage storage, TransactionalFiles files) {
        this.companies = companies;
        this.tenant = tenant;
        this.sanitizer = sanitizer;
        this.storage = storage;
        this.files = files;
    }

    @Transactional
    public Company change(CompanyImage kind, byte[] content, Long adminId) {
        SanitizedImage image = sanitized(kind, content);
        return replace(kind, files.save(image.content(), image.extension()), adminId);
    }

    @Transactional
    public Company remove(CompanyImage kind, Long adminId) {
        return replace(kind, null, adminId);
    }

    @Transactional(readOnly = true)
    public StoredImage read(CompanyImage kind) {
        String key = companies.findById(companyId()).orElseThrow().imageKey(kind);
        if (key == null) {
            throw new NotFoundException("La empresa no cargó esa imagen.");
        }
        return new StoredImage(key, storage.load(key));
    }

    private SanitizedImage sanitized(CompanyImage kind, byte[] content) {
        return switch (kind) {
            case LOGO -> {
                requireUpTo(MAX_LOGO_MB, content, "El logo admite hasta 2 MB.");
                yield sanitizer.sanitize(content, LOGO_SIDE);
            }
            // Always a JPG: a photo saved as PNG weighs several times more, and every visitor downloads it.
            case COVER -> {
                requireUpTo(MAX_COVER_MB, content, "La imagen admite hasta 5 MB.");
                yield sanitizer.sanitizeAsJpeg(content, COVER_SIDE);
            }
        };
    }

    private static void requireUpTo(int megabytes, byte[] content, String message) {
        if (content.length > megabytes * BYTES_PER_MB) {
            throw new BusinessRuleException(message);
        }
    }

    private Company replace(CompanyImage kind, @Nullable String newKey, Long adminId) {
        Company company = companies.findByIdForUpdate(companyId()).orElseThrow();
        String oldKey = company.imageKey(kind);
        company.changeImage(kind, newKey);
        if (oldKey != null) {
            files.delete(oldKey);
        }
        log.info("Imagen {} de la empresa {} {} por el usuario {}.", kind, company.getId(),
                newKey == null ? "quitada" : "cambiada", adminId);
        return company;
    }

    private Long companyId() {
        return tenant.companyId().orElseThrow();
    }

    /** @param key also tells one image from the next one: it changes with each upload */
    public record StoredImage(String key, byte[] content) {
    }
}
