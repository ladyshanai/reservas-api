package com.reservas.api.core.offering.web;

import org.springframework.stereotype.Component;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import com.reservas.api.core.offering.service.OfferingAccess;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Turns away the requests to a service that the current company has disabled. See {@link RequiresOffering}. */
@Component
public class OfferingAccessInterceptor implements HandlerInterceptor {

    private final OfferingAccess access;

    public OfferingAccessInterceptor(OfferingAccess access) {
        this.access = access;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (handler instanceof HandlerMethod method) {
            RequiresOffering required = requiredBy(method);
            if (required != null) {
                access.operational(required.value());
            }
        }
        return true;
    }

    private static RequiresOffering requiredBy(HandlerMethod method) {
        RequiresOffering onMethod = method.getMethodAnnotation(RequiresOffering.class);
        return onMethod != null ? onMethod
                : AnnotatedElementUtils.findMergedAnnotation(method.getBeanType(), RequiresOffering.class);
    }
}
