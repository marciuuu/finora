package com.finora.domain.finance;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;
import java.util.regex.Pattern;

public final class Money {

    public static final int INTERNAL_SCALE = 4;
    public static final int INPUT_MAX_SCALE = 2;
    public static final int MAX_INTEGER_DIGITS = 15;
    public static final BigDecimal MAX_AMOUNT = new BigDecimal("999999999999999.99");
    public static final RoundingMode ROUNDING_MODE = RoundingMode.HALF_EVEN;

    private static final int MAX_RAW_INPUT_LENGTH = 18;
    private static final Pattern PLAIN_DECIMAL_PATTERN = Pattern.compile("^\\d{1,15}(?:\\.\\d{1,2})?$");

    private final BigDecimal amount;
    private final CurrencyCode currency;

    private Money(BigDecimal amount, CurrencyCode currency) {
        this.amount = amount;
        this.currency = currency;
    }

    public static Money of(BigDecimal input) {
        if (input == null || input.signum() <= 0) {
            throw new IllegalArgumentException("Informe um valor maior que zero.");
        }
        if (input.scale() > INPUT_MAX_SCALE) {
            throw new IllegalArgumentException("Informe um valor com no máximo duas casas decimais.");
        }
        long integerDigits = (long) input.precision() - (long) input.scale();
        if (integerDigits > MAX_INTEGER_DIGITS || input.compareTo(MAX_AMOUNT) > 0) {
            throw new IllegalArgumentException("O valor informado excede o limite máximo permitido.");
        }
        return new Money(input.setScale(INTERNAL_SCALE, ROUNDING_MODE), CurrencyCode.BRL);
    }

    public static Money of(String rawInput) {
        if (rawInput == null || rawInput.isBlank()) {
            throw new IllegalArgumentException("Informe um valor maior que zero.");
        }
        String trimmed = rawInput.trim();
        if (trimmed.length() > MAX_RAW_INPUT_LENGTH || !PLAIN_DECIMAL_PATTERN.matcher(trimmed).matches()) {
            throw new IllegalArgumentException("Informe um valor decimal válido.");
        }
        return of(new BigDecimal(trimmed));
    }

    public static Money fromPersistence(BigDecimal storedAmount, CurrencyCode currency) {
        if (storedAmount == null || storedAmount.signum() <= 0) {
            throw new IllegalArgumentException("Stored monetary amount must be positive.");
        }
        if (currency == null) {
            throw new IllegalArgumentException("Currency must not be null.");
        }
        long integerDigits = (long) storedAmount.precision() - (long) storedAmount.scale();
        if (integerDigits > MAX_INTEGER_DIGITS) {
            throw new IllegalArgumentException("Stored monetary amount exceeds database precision.");
        }
        if (storedAmount.stripTrailingZeros().scale() > INTERNAL_SCALE) {
            throw new IllegalArgumentException("Stored monetary amount exceeds internal precision.");
        }
        return new Money(storedAmount.setScale(INTERNAL_SCALE, ROUNDING_MODE), currency);
    }

    public BigDecimal amount() {
        return amount;
    }

    public CurrencyCode currency() {
        return currency;
    }

    public Money add(Money other) {
        if (other == null) {
            throw new IllegalArgumentException("Money operand must not be null.");
        }
        if (this.currency != other.currency) {
            throw new IllegalArgumentException("Cannot add Money with different currencies.");
        }
        BigDecimal sum = this.amount.add(other.amount).setScale(INTERNAL_SCALE, ROUNDING_MODE);
        return new Money(sum, this.currency);
    }

    public BigDecimal toDisplayScale() {
        return amount.setScale(INPUT_MAX_SCALE, ROUNDING_MODE);
    }

    public String toPlainString() {
        return toDisplayScale().toPlainString();
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Money money)) {
            return false;
        }
        return amount.compareTo(money.amount) == 0 && currency == money.currency;
    }

    @Override
    public int hashCode() {
        return Objects.hash(amount.stripTrailingZeros(), currency);
    }

    @Override
    public String toString() {
        return "Money[amount=" + toPlainString() + ", currency=" + currency + "]";
    }
}
