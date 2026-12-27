package com.reservas.api.common.security;

import java.io.IOException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.lang.Nullable;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import com.reservas.api.common.security.AccountStatus.Account;
import com.reservas.api.common.tenant.TenantContext;
import com.reservas.api.common.web.CompanyAddress;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * Puts the company of the logged-in user in the tenant context and always clears it afterwards. If the user or the
 * company was deactivated, it closes the session instead: the request goes on as if nobody had logged in.
 */
public class TenantFromSessionFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(TenantFromSessionFilter.class);

    private final TenantContext tenantContext;
    private final AccountStatus accounts;
    private final CompanyAddress addresses;

    public TenantFromSessionFilter(TenantContext tenantContext, AccountStatus accounts, CompanyAddress addresses) {
        this.tenantContext = tenantContext;
        this.accounts = accounts;
        this.addresses = addresses;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthenticatedUser user) {
            accounts.current(user).ifPresentOrElse(account -> enter(account, request), () -> {
                log.warn("Sesión cerrada por cuenta inactiva: empresa={}, usuario={}", user.companyId(), user.userId());
                close(request.getSession(false));
            });
        }
        try {
            chain.doFilter(request, response);
        } finally {
            tenantContext.clear();
        }
    }

    /** The session goes on with the role of this moment, and only at the address of its own company. */
    private void enter(Account account, HttpServletRequest request) {
        AuthenticatedUser user = account.user();
        if (addresses.slugOf(request).filter(slug -> !slug.equals(account.companySlug())).isPresent()) {
            log.warn("Sesión usada en la dirección de otra empresa: empresa={}, usuario={}", user.companyId(),
                    user.userId());
            SecurityContextHolder.clearContext();
            return;
        }
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user, null, user.authorities()));
        SecurityContextHolder.setContext(context);
        tenantContext.set(user.companyId());
    }

    private static void close(@Nullable HttpSession session) {
        SecurityContextHolder.clearContext();
        if (session != null) {
            session.invalidate();
        }
    }
}
