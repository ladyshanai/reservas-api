package com.reservas.api.common.web;

import java.io.IOException;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.HandlerExceptionResolver;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Rejects oversized uploads before anything reads the body.
 * Without it, the security filters parse the multipart body first and an oversized file ends in
 * the server's default HTML error page instead of our JSON error.
 * The error is answered by the GlobalExceptionHandler (413, Spanish message).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class UploadSizeLimitFilter extends OncePerRequestFilter {

    private final long maxRequestBytes;
    private final HandlerExceptionResolver exceptionResolver;

    public UploadSizeLimitFilter(@Value("${spring.servlet.multipart.max-request-size}") DataSize maxRequestSize,
                                 @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver) {
        this.maxRequestBytes = maxRequestSize.toBytes();
        this.exceptionResolver = exceptionResolver;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (isMultipart(request) && request.getContentLengthLong() > maxRequestBytes) {
            exceptionResolver.resolveException(request, response, null,
                    new MaxUploadSizeExceededException(maxRequestBytes));
            return;
        }
        chain.doFilter(request, response);
    }

    private static boolean isMultipart(HttpServletRequest request) {
        String contentType = request.getContentType();
        return contentType != null && contentType.toLowerCase().startsWith("multipart/");
    }
}
