package com.reservas.api.common.domain;

import java.util.Optional;

import com.reservas.api.common.exception.BusinessRuleException;

/**
 * Normalizes phone numbers: only digits are stored,
 * so "2475 40-8616" and "2475408616" are the same number.
 */
public final class PhoneNumber {

    private static final int MIN_DIGITS = 8;
    private static final int MAX_DIGITS = 15;

    private PhoneNumber() {
    }

    /** Same as {@link #normalize} but without an error, for lookups where a bad phone simply matches nothing. */
    public static Optional<String> tryNormalize(String phone) {
        try {
            return Optional.of(normalize(phone));
        } catch (BusinessRuleException e) {
            return Optional.empty();
        }
    }

    public static String normalize(String phone) {
        String digits = phone == null ? "" : phone.replaceAll("\\D", "");
        if (digits.length() < MIN_DIGITS || digits.length() > MAX_DIGITS) {
            throw new BusinessRuleException("El teléfono debe tener entre 8 y 15 dígitos.");
        }
        return digits;
    }
}
