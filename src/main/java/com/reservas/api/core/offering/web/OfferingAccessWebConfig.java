package com.reservas.api.core.offering.web;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** On every path, so a new endpoint only has to say which service it belongs to. */
@Configuration(proxyBeanMethods = false)
public class OfferingAccessWebConfig implements WebMvcConfigurer {

    private final OfferingAccessInterceptor interceptor;

    public OfferingAccessWebConfig(OfferingAccessInterceptor interceptor) {
        this.interceptor = interceptor;
    }

    /** Last: the public pages first need to know the company (PublicCompanyTenantInterceptor). */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(interceptor).order(Ordered.LOWEST_PRECEDENCE);
    }
}
