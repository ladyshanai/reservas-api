package com.reservas.api.core.company.web;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Every public endpoint of a company runs as that company. */
@Configuration(proxyBeanMethods = false)
public class PublicApiWebConfig implements WebMvcConfigurer {

    private final PublicCompanyTenantInterceptor tenantInterceptor;

    public PublicApiWebConfig(PublicCompanyTenantInterceptor tenantInterceptor) {
        this.tenantInterceptor = tenantInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(tenantInterceptor).addPathPatterns(PublicCompanyTenantInterceptor.PATH);
    }
}
