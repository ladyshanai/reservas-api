package com.reservas.api.transfers.domain;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * What the company typed to find a parcel, ready to compare: words of the customer's name (any order,
 * without accents), part of the booking code, or part of the phone. A blank text matches everything.
 */
public record ParcelSearch(List<String> nameWords, Optional<String> code, Optional<String> phoneDigits) {

    /** Shorter numbers would match almost any phone. */
    private static final int MIN_PHONE_DIGITS = 3;
    private static final Pattern PHONE_TEXT = Pattern.compile("^[\\d\\s()+-]+$");
    private static final Pattern ACCENTS = Pattern.compile("\\p{M}+");

    public static ParcelSearch of(@Nullable String typed) {
        String text = typed == null ? "" : typed.strip();
        if (text.isEmpty()) {
            return new ParcelSearch(List.of(), Optional.empty(), Optional.empty());
        }
        String simple = ACCENTS.matcher(Normalizer.normalize(text, Normalizer.Form.NFD)).replaceAll("")
                .toLowerCase(Locale.ROOT);
        String code = text.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
        String digits = text.replaceAll("\\D", "");
        boolean isPhone = PHONE_TEXT.matcher(text).matches() && digits.length() >= MIN_PHONE_DIGITS;
        return new ParcelSearch(List.of(simple.split("\\s+")),
                code.isEmpty() ? Optional.empty() : Optional.of(code),
                isPhone ? Optional.of(digits) : Optional.empty());
    }

    public boolean matchesEverything() {
        return nameWords.isEmpty();
    }
}
