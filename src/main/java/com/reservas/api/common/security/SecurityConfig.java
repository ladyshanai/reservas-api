package com.reservas.api.common.security;

import java.util.List;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.ServletContextInitializer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.CredentialsExpiredException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.session.HttpSessionEventPublisher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.servlet.HandlerExceptionResolver;

import com.reservas.api.common.tenant.TenantContext;
import com.reservas.api.common.web.CompanyAddress;
import com.reservas.api.common.web.HostOnlyCookies;
import com.reservas.api.common.web.IdempotencyKey;
import com.reservas.api.common.web.PublicApi;
import com.reservas.api.common.web.RetrySecret;

/** API security: cookie session, CSRF for SPA, restricted CORS and role rules. */
@Configuration(proxyBeanMethods = false)
public class SecurityConfig {

    private static final String SESSION_COOKIE = "JSESSIONID";

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http,
                                            SecurityContextRepository contextRepository,
                                            CookieCsrfTokenRepository csrfRepository,
                                            SessionRegistry sessionRegistry,
                                            TenantContext tenantContext,
                                            AccountStatus accounts,
                                            CompanyAddress addresses,
                                            HostOnlyCookies cookies,
                                            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver)
            throws Exception {
        http
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.POST, "/api/v1/sessions").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/csrf-token").permitAll()
                // Public layer: customers book and look up their bookings without an account (CSRF still applies).
                .requestMatchers("/api/v1/public/**").permitAll()
                // Admin layer: only the company's staff has an account. Whatever is not listed is for administrators.
                .requestMatchers(OperatorEndpoints.MATCHER).hasAnyRole("ADMIN", "OPERATOR")
                .requestMatchers("/api/**").hasRole("ADMIN")
                .anyRequest().denyAll())
            .csrf(csrf -> csrf.spa().csrfTokenRepository(csrfRepository)
                // Called by the payment provider, not by a browser: each notice carries a signature instead.
                .ignoringRequestMatchers(PathPatternRequestMatcher.withDefaults()
                        .matcher(HttpMethod.POST, PublicApi.PAYMENT_NOTIFICATIONS)))
            .cors(cors -> { })
            .securityContext(ctx -> ctx.securityContextRepository(contextRepository))
            .sessionManagement(session -> session
                .sessionFixation(fixation -> fixation.changeSessionId())
                // No limit of sessions; the registry only lets a password change close the other ones.
                .sessionConcurrency(concurrency -> concurrency.maximumSessions(-1)
                        .sessionRegistry(sessionRegistry)
                        .expiredSessionStrategy(event -> resolver.resolveException(event.getRequest(),
                                event.getResponse(), null, new CredentialsExpiredException("Session closed")))))
            .formLogin(form -> form.disable())
            .httpBasic(basic -> basic.disable())
            .logout(logout -> logout
                .logoutRequestMatcher(PathPatternRequestMatcher.withDefaults()
                        .matcher(HttpMethod.DELETE, "/api/v1/sessions/current"))
                .logoutSuccessHandler((request, response, auth) -> response.setStatus(204))
                .deleteCookies(cookies.nameOf(SESSION_COOKIE)))
            // 401/403 go through GlobalExceptionHandler: same error format everywhere.
            .exceptionHandling(errors -> errors
                .authenticationEntryPoint((request, response, ex) -> resolver.resolveException(request, response, null, ex))
                .accessDeniedHandler((request, response, ex) -> resolver.resolveException(request, response, null, ex)))
            // Before the anonymous one, which takes over when a session is closed here.
            .addFilterBefore(new TenantFromSessionFilter(tenantContext, accounts, addresses), AnonymousAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    /** No company's address can plant the session cookie of another (see HostOnlyCookies). */
    @Bean
    ServletContextInitializer sessionCookieName(HostOnlyCookies cookies) {
        return servletContext -> servletContext.getSessionCookieConfig().setName(cookies.nameOf(SESSION_COOKIE));
    }

    @Bean
    SessionRegistry sessionRegistry() {
        return new SessionRegistryImpl();
    }

    /** Tells the registry when a session ends or changes its id. */
    @Bean
    HttpSessionEventPublisher httpSessionEventPublisher() {
        return new HttpSessionEventPublisher();
    }

    @Bean
    CookieCsrfTokenRepository csrfTokenRepository() {
        CookieCsrfTokenRepository repository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        repository.setCookiePath("/");
        repository.setCookieCustomizer(cookie -> cookie.secure(true).sameSite("Lax"));
        return repository;
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        // BCrypt by default, with a {bcrypt} prefix so the algorithm can be migrated later.
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(@Value("${app.cors.origin}") String origin) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(List.of(origin));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE"));
        config.setAllowedHeaders(List.of("Content-Type", "X-XSRF-TOKEN", IdempotencyKey.HEADER,
                RetrySecret.HEADER));
        config.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}
