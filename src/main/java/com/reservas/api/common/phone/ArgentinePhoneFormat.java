package com.reservas.api.common.phone;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

/**
 * Argentine mobiles, stored as area code + number without prefixes: 10 digits, e.g. "2475408616".
 * Accepts the usual ways to write them: spaces, dashes and parentheses, "+54" or "0054", the "9" of mobiles,
 * the trunk "0" and the "15" after the area code. Numbers from other countries are not accepted.
 */
@Component
public class ArgentinePhoneFormat implements PhoneFormat {

    private static final Pattern ALLOWED_CHARACTERS = Pattern.compile("^[0-9 +()\\-]{1,30}$");
    private static final Pattern NATIONAL_NUMBER = Pattern.compile("^[1-3][0-9]{9}$");
    private static final String INTERNATIONAL_PREFIX = "00";
    private static final String COUNTRY_CODE = "54";
    private static final String TRUNK_PREFIX = "0";
    private static final String MOBILE_PREFIX = "9";
    private static final String LOCAL_MOBILE_PREFIX = "15";
    private static final int NATIONAL_DIGITS = 10;
    private static final String BUENOS_AIRES = "11";
    /** Area codes of 3 digits (ENACOM numbering plan); "11" has 2 and every other one has 4. */
    private static final Set<String> THREE_DIGIT_AREA_CODES = Set.of(
            "220", "221", "223", "230", "236", "237", "249", "260", "261", "263", "264", "266", "280",
            "291", "294", "297", "298", "299", "341", "342", "343", "345", "348", "351", "353", "358",
            "362", "364", "370", "376", "379", "380", "381", "383", "385", "387", "388");

    @Override
    public Optional<String> canonical(String phone) {
        if (phone == null || !ALLOWED_CHARACTERS.matcher(phone.strip()).matches()) {
            return Optional.empty();
        }
        String digits = phone.replaceAll("\\D", "");
        boolean international = phone.strip().startsWith("+") || digits.startsWith(INTERNATIONAL_PREFIX);
        if (digits.startsWith(INTERNATIONAL_PREFIX)) {
            digits = digits.substring(INTERNATIONAL_PREFIX.length());
        }
        // Area codes start with 1, 2 or 3, so a leading "54" in a longer number is always the country code.
        if (digits.startsWith(COUNTRY_CODE) && (international || digits.length() > NATIONAL_DIGITS)) {
            digits = digits.substring(COUNTRY_CODE.length());
        } else if (international) {
            return Optional.empty();
        }
        digits = withoutPrefix(withoutPrefix(digits, TRUNK_PREFIX), MOBILE_PREFIX);
        if (digits.length() == NATIONAL_DIGITS + LOCAL_MOBILE_PREFIX.length()) {
            digits = withoutLocalMobilePrefix(digits);
        }
        return NATIONAL_NUMBER.matcher(digits).matches() ? Optional.of(digits) : Optional.empty();
    }

    @Override
    public String invalidMessage() {
        return "Ingresá un celular de Argentina con código de área, sin 0 ni 15. Por ejemplo: 2475 408616.";
    }

    private static String withoutPrefix(String digits, String prefix) {
        return digits.startsWith(prefix) ? digits.substring(prefix.length()) : digits;
    }

    /** "2475 15 408616" → "2475 408616". The "15" goes right after the area code. */
    private static String withoutLocalMobilePrefix(String digits) {
        int areaCodeLength = areaCodeLength(digits);
        if (digits.startsWith(LOCAL_MOBILE_PREFIX, areaCodeLength)) {
            return removeAt(digits, areaCodeLength);
        }
        // An area code missing from the table: accept the "15" only where there is no doubt about it.
        Set<String> candidates = new HashSet<>();
        for (int position = BUENOS_AIRES.length(); position <= 4; position++) {
            if (digits.startsWith(LOCAL_MOBILE_PREFIX, position)) {
                candidates.add(removeAt(digits, position));
            }
        }
        return candidates.size() == 1 ? candidates.iterator().next() : digits;
    }

    private static int areaCodeLength(String digits) {
        if (digits.startsWith(BUENOS_AIRES)) {
            return BUENOS_AIRES.length();
        }
        return THREE_DIGIT_AREA_CODES.contains(digits.substring(0, 3)) ? 3 : 4;
    }

    private static String removeAt(String digits, int position) {
        return digits.substring(0, position) + digits.substring(position + LOCAL_MOBILE_PREFIX.length());
    }
}
