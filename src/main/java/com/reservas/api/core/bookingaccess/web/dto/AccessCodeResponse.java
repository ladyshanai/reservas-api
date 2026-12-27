package com.reservas.api.core.bookingaccess.web.dto;

import java.time.Instant;

import com.reservas.api.core.bookingaccess.service.AccessCodes.IssuedCode;

/** Shown once, to who asked for it. */
public record AccessCodeResponse(String accessCode, Instant expiresAt) {

    public static AccessCodeResponse from(IssuedCode issued) {
        return new AccessCodeResponse(issued.code(), issued.expiresAt());
    }
}
