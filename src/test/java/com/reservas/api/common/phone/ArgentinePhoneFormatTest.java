package com.reservas.api.common.phone;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import com.reservas.api.common.exception.BusinessRuleException;

class ArgentinePhoneFormatTest {

    private final PhoneFormat phones = new ArgentinePhoneFormat();

    @ParameterizedTest
    @ValueSource(strings = {
            "2475408616", "2475 408616", "2475 40-8616", "(2475) 40-8616", " 2475408616 ",
            "02475 408616", "2475 15 408616", "02475 15 40-8616",
            "+54 9 2475 408616", "+5492475408616", "+54 2475 408616", "542475408616", "5492475408616",
            "0054 9 2475 408616", "9 2475 408616", "+54 9 2475 15 408616"})
    void everyUsualWayToWriteAMobileGivesTheSameNumber(String typed) {
        assertThat(phones.canonical(typed)).contains("2475408616");
    }

    @ParameterizedTest
    @ValueSource(strings = {"11 5555-0000", "011 15 5555-0000", "+54 9 11 5555 0000", "11 15 5555 0000"})
    void buenosAiresHasATwoDigitAreaCode(String typed) {
        assertThat(phones.canonical(typed)).contains("1155550000");
    }

    @ParameterizedTest
    @ValueSource(strings = {"351 15 123 4567", "0351 15 1234567", "+54 9 351 1234567"})
    void threeDigitAreaCodesDropThe15AfterThem(String typed) {
        assertThat(phones.canonical(typed)).contains("3511234567");
    }

    @Test
    void a15ThatIsPartOfTheNumberStays() {
        assertThat(phones.canonical("2475 151234")).contains("2475151234");
        assertThat(phones.canonical("11 1515 0000")).contains("1115150000");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            "408616", "15 408616", "2475 4086", "24754086161234", "abc2475408616", "2475.408616",
            "+598 99 123 456", "+1 202 555 0100", "0059899123456", "5475408616", "9999999999",
            "1234567890123456789012345678901"})
    void rejectsWhatIsNotAnArgentineMobileWithAreaCode(String typed) {
        assertThat(phones.canonical(typed)).isEmpty();
    }

    @Test
    void requireExplainsHowToWriteIt() {
        assertThat(phones.require("+54 9 2475 15 408616")).isEqualTo("2475408616");
        assertThatThrownBy(() -> phones.require("408616"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("con código de área, sin 0 ni 15");
    }

    @Test
    void sameComparesNumbersWhateverTheFormat() {
        assertThat(phones.same("2475408616", "+54 9 2475 15 40-8616")).isTrue();
        assertThat(phones.same("2475408616", "2475408617")).isFalse();
        assertThat(phones.same("2475408616", "")).isFalse();
        assertThat(phones.same("2475408616", null)).isFalse();
    }

    @Test
    void sameStillFindsNumbersSavedBeforeTheFormat() {
        // Saved as digits only, without area code: compared digit by digit.
        assertThat(phones.same("44086160", "4408-6160")).isTrue();
        // Saved with country code and 9: compared in the stored form.
        assertThat(phones.same("5492475408616", "2475 408616")).isTrue();
    }
}
