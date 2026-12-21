package com.reservas.api.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.reservas.api.notification.domain.InternationalPhone;

/** Local Argentine numbers become +54 9 ..., numbers that already have a country code are kept. */
class InternationalPhoneTest {

    @ParameterizedTest
    @CsvSource({
            "2475408616, +5492475408616",
            "02475 40-8616, +5492475408616",
            "1155550000, +5491155550000",
            "011 5555-0000, +5491155550000",
            "+54 9 11 5555-0000, +5491155550000",
            "+54 11 5555-0000, +5491155550000",
            "5491155550000, +5491155550000",
            "0059899123456, +59899123456"})
    void addsCountryCodeAndMobilePrefixWhenMissing(String typed, String expected) {
        assertThat(InternationalPhone.from(typed, "54", "9").e164()).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "abc", "0000000000000000000"})
    void rejectsWhatCannotBeAPhone(String typed) {
        assertThatThrownBy(() -> InternationalPhone.from(typed, "54", "9"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void neverShowsTheWholeNumber() {
        InternationalPhone phone = InternationalPhone.from("2475408616", "54", "9");

        assertThat(phone.masked()).isEqualTo("••••8616");
        assertThat(phone.toString()).isEqualTo("••••8616");
    }
}
