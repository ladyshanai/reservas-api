package com.reservas.api.transfers.parcel.domain;

import java.text.Normalizer;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import com.reservas.api.common.exception.BusinessRuleException;

/**
 * What the company typed to find a parcel, ready to compare: words of the customer's name (any order,
 * without accents), part of the booking code, or part of the phone. A blank text matches everything.
 * The travel dates are both included, and either one can be left open.
 */
public record ParcelSearch(List<String> nameWords, Optional<String> code, Optional<String> phoneDigits,
                           Optional<LocalDate> from, Optional<LocalDate> to) {

    /** Shorter numbers would match almost any phone. */
    private static final int MIN_PHONE_DIGITS = 3;
    private static final Pattern PHONE_TEXT = Pattern.compile("^[\\d\\s()+-]+$");
    private static final Pattern ACCENTS = Pattern.compile("\\p{M}+");

    public ParcelSearch {
        if (from.isPresent() && to.isPresent() && to.get().isBefore(from.get())) {
            throw new BusinessRuleException("La fecha «Hasta» no puede ser anterior a «Desde».");
        }
    }

    public static ParcelSearch of(@Nullable String typed, @Nullable LocalDate from, @Nullable LocalDate to) {
        String text = typed == null ? "" : typed.strip();
        if (text.isEmpty()) {
            return new ParcelSearch(List.of(), Optional.empty(), Optional.empty(),
                    Optional.ofNullable(from), Optional.ofNullable(to));
        }
        String simple = ACCENTS.matcher(Normalizer.normalize(text, Normalizer.Form.NFD)).replaceAll("")
                .toLowerCase(Locale.ROOT);
        String code = text.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
        String digits = text.replaceAll("\\D", "");
        boolean isPhone = PHONE_TEXT.matcher(text).matches() && digits.length() >= MIN_PHONE_DIGITS;
        return new ParcelSearch(List.of(simple.split("\\s+")),
                code.isEmpty() ? Optional.empty() : Optional.of(code),
                isPhone ? Optional.of(digits) : Optional.empty(),
                Optional.ofNullable(from), Optional.ofNullable(to));
    }

    public boolean matchesAnyText() {
        return nameWords.isEmpty();
    }
}
