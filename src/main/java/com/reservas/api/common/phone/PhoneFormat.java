package com.reservas.api.common.phone;

import java.util.Optional;

import com.reservas.api.common.exception.BusinessRuleException;

/**
 * How customers' phones are written in one country. A customer can type the same number in many ways
 * ("+54 9 2475 40-8616", "02475 15 408616"); every booking stores it in a single form, so lookups and
 * the daily limit per phone do not depend on how it was typed. One implementation per country.
 */
public interface PhoneFormat {

    /** The number in the form it is stored in, or empty if it is not a valid number for this country. */
    Optional<String> canonical(String phone);

    /** Message for a number that {@link #canonical} rejects, in the customer's words. */
    String invalidMessage();

    /** For new bookings: the stored form, or a 422 if the number is not valid. */
    default String require(String phone) {
        return canonical(phone).orElseThrow(() -> new BusinessRuleException(invalidMessage()));
    }

    /**
     * True if both are the same number, whatever way each was written. A number that is not valid
     * (e.g. one saved before this format existed) is compared by its digits.
     */
    default boolean same(String stored, String typed) {
        String typedDigits = comparable(typed);
        return !typedDigits.isEmpty() && comparable(stored).equals(typedDigits);
    }

    private String comparable(String phone) {
        return canonical(phone).orElseGet(() -> phone == null ? "" : phone.replaceAll("\\D", ""));
    }
}
