package com.reservas.api.common.persistence;

import org.hibernate.cfg.MultiTenancySettings;
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.reservas.api.common.tenant.CurrentTenant;

/** Registers the tenant resolver in Hibernate. */
@Configuration(proxyBeanMethods = false)
public class HibernateTenantConfig {

    @Bean
    HibernatePropertiesCustomizer tenantResolverCustomizer(CurrentTenant currentTenant) {
        TenantIdentifierResolver resolver = new TenantIdentifierResolver(currentTenant);
        return properties -> properties.put(MultiTenancySettings.MULTI_TENANT_IDENTIFIER_RESOLVER, resolver);
    }
}
