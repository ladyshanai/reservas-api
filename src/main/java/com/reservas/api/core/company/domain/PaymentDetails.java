package com.reservas.api.core.company.domain;

import java.util.stream.IntStream;

import org.springframework.lang.Nullable;

/**
 * What a customer reads to pay the company directly. Blank values are the same as none.
 *
 * @param holder  owner of the account, for transfers
 * @param alias   of the account, for transfers
 * @param account CBU or CVU, for transfers
 */
public record PaymentDetails(@Nullable String instructions, @Nullable String holder, @Nullable String alias,
                             @Nullable String account) {

    public static final PaymentDetails NONE = new PaymentDetails(null, null, null, null);

    private static final int ACCOUNT_LENGTH = 22;
    private static final int BANK_LENGTH = 8;
    private static final int[] WEIGHTS = {3, 1, 7, 9};

    public PaymentDetails {
        instructions = blankToNull(instructions);
        holder = blankToNull(holder);
        alias = blankToNull(alias);
        account = blankToNull(account);
    }

    public PaymentDetails onlyInstructions() {
        return new PaymentDetails(instructions, null, null, null);
    }

    /** Whether a customer would know to whom and where to transfer. */
    public boolean allowTransfers() {
        return holder != null && (alias != null || account != null);
    }

    /** A CBU or CVU has two blocks, each one ending in its own check digit: a mistyped number does not pass. */
    public static boolean isAccount(String number) {
        return number.matches("[0-9]{" + ACCOUNT_LENGTH + "}")
                && hasCheckDigit(number.substring(0, BANK_LENGTH)) && hasCheckDigit(number.substring(BANK_LENGTH));
    }

    private static boolean hasCheckDigit(String block) {
        int last = block.length() - 1;
        int sum = IntStream.range(0, last)
                .map(i -> Character.digit(block.charAt(i), 10) * WEIGHTS[(last - 1 - i) % WEIGHTS.length])
                .sum();
        return (10 - sum % 10) % 10 == Character.digit(block.charAt(last), 10);
    }

    private static @Nullable String blankToNull(@Nullable String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    /** Keeps the account out of logs. */
    @Override
    public String toString() {
        return "PaymentDetails[]";
    }
}
