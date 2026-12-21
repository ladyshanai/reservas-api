package com.reservas.api.notification.domain;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * A phone in international format (E.164), the way WhatsApp and SMS providers expect it.
 * Customers type local numbers ("2475 408616", "011 5555-0000"), so a number without country code
 * gets the default country and the mobile prefix (in Argentina: +54 and 9).
 */
public final class InternationalPhone {

    private static final Pattern E164_DIGITS = Pattern.compile("^[1-9][0-9]{7,14}$");
    private static final String INTERNATIONAL_PREFIX = "00";
    private static final String TRUNK_PREFIX = "0";
    /** Shortest local number that still has an area code (e.g. 11 + 8 digits in Argentina). */
    private static final int MIN_LOCAL_DIGITS = 10;

    private final String digits;

    private InternationalPhone(String digits) {
        if (!E164_DIGITS.matcher(digits).matches()) {
            throw new IllegalArgumentException("Not an international phone number");
        }
        this.digits = digits;
    }

    /**
     * @param phone        the phone as the customer typed it (only its digits are used)
     * @param countryCode  default country code, e.g. "54"
     * @param mobilePrefix digit that goes between country code and number for mobiles ("9" in Argentina,
     *                     empty where there is none)
     */
    public static InternationalPhone from(String phone, String countryCode, String mobilePrefix) {
        Objects.requireNonNull(countryCode, "countryCode");
        Objects.requireNonNull(mobilePrefix, "mobilePrefix");
        String digits = phone == null ? "" : phone.replaceAll("\\D", "");
        if (digits.startsWith(INTERNATIONAL_PREFIX)) {
            return new InternationalPhone(digits.substring(INTERNATIONAL_PREFIX.length()));
        }
        if (digits.startsWith(countryCode) && digits.length() > countryCode.length() + MIN_LOCAL_DIGITS - 1) {
            String national = digits.substring(countryCode.length());
            return new InternationalPhone(countryCode + withMobilePrefix(national, mobilePrefix));
        }
        String national = digits.startsWith(TRUNK_PREFIX) ? digits.substring(TRUNK_PREFIX.length()) : digits;
        return new InternationalPhone(countryCode + withMobilePrefix(national, mobilePrefix));
    }

    private static String withMobilePrefix(String national, String mobilePrefix) {
        return national.startsWith(mobilePrefix) ? national : mobilePrefix + national;
    }

    /** E.164 with the plus sign, e.g. "+5492475408616". */
    public String e164() {
        return "+" + digits;
    }

    /** Safe to show or log: only the last 4 digits, e.g. "••••8616". */
    public String masked() {
        return "••••" + digits.substring(digits.length() - 4);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof InternationalPhone phone && phone.digits.equals(digits);
    }

    @Override
    public int hashCode() {
        return digits.hashCode();
    }

    /** Never prints the whole number, so it can't leak into a log by accident. */
    @Override
    public String toString() {
        return masked();
    }
}
