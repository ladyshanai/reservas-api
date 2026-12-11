package com.reservas.api.common.security;

import java.io.IOException;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import com.reservas.api.common.tenant.TenantContext;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Puts the company of the logged-in user in the tenant context and always clears it afterwards. */
public class TenantFromSessionFilter extends OncePerRequestFilter {

    private final TenantContext tenantContext;

    public TenantFromSessionFilter(TenantContext tenantContext) {
        this.tenantContext = tenantContext;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthenticatedUser user) {
            tenantContext.set(user.companyId());
        }
        try {
            chain.doFilter(request, response);
        } finally {
            tenantContext.clear();
        }
    }
}
