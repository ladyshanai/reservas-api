package com.reservas.api.core.company.web;

import java.util.Map;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

import com.reservas.api.common.exception.NotFoundException;
import com.reservas.api.common.tenant.TenantContext;
import com.reservas.api.core.company.repository.CompanyRepository;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Public pages have no session: the company comes from the URL (/api/v1/public/companies/{slug}/...).
 * The whole request runs as that company, so Hibernate only reads and writes its data.
 * An unknown or inactive company answers 404 before reaching any controller.
 */
@Component
public class PublicCompanyTenantInterceptor implements HandlerInterceptor {

    static final String PATH = "/api/v1/public/companies/{slug}/**";
    private static final Pattern SLUG = Pattern.compile("^[a-z0-9-]{1,60}$");
    private static final String NOT_FOUND = "La empresa indicada no existe o no está activa.";

    private final CompanyRepository companies;
    private final TenantContext tenantContext;

    public PublicCompanyTenantInterceptor(CompanyRepository companies, TenantContext tenantContext) {
        this.companies = companies;
        this.tenantContext = tenantContext;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        @SuppressWarnings("unchecked")
        Map<String, String> variables =
                (Map<String, String>) request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        String slug = variables == null ? null : variables.get("slug");
        // Anything that cannot be a slug is simply "not found", without touching the database.
        if (slug == null || !SLUG.matcher(slug).matches()) {
            throw new NotFoundException(NOT_FOUND);
        }
        tenantContext.set(companies.getActiveBySlug(slug).getId());
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler,
                                Exception ex) {
        tenantContext.clear();
    }
}
