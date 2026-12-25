package com.finora.domain.finance;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Objects;

public final class TransactionDate {

    public static final LocalDate MIN_DATE = LocalDate.of(2000, 1, 1);
    private static final long UTC_FUTURE_TOLERANCE_DAYS = 1L;

    private final LocalDate value;

    private TransactionDate(LocalDate value) {
        this.value = value;
    }

    public static TransactionDate of(LocalDate value) {
        return of(value, Clock.systemUTC());
    }

    public static TransactionDate of(LocalDate value, Clock clock) {
        if (value == null) {
            throw new IllegalArgumentException("Verifique a data informada.");
        }
        if (clock == null) {
            throw new IllegalArgumentException("Clock must not be null.");
        }
        LocalDate maxAllowedDate = LocalDate.now(clock.withZone(ZoneOffset.UTC))
                .plusDays(UTC_FUTURE_TOLERANCE_DAYS);
        if (value.isBefore(MIN_DATE) || value.isAfter(maxAllowedDate)) {
            throw new IllegalArgumentException("Verifique a data informada.");
        }
        return new TransactionDate(value);
    }

    public static TransactionDate fromPersistence(LocalDate value) {
        if (value == null || value.isBefore(MIN_DATE)) {
            throw new IllegalArgumentException("Verifique a data informada.");
        }
        return new TransactionDate(value);
    }

    public LocalDate value() {
        return value;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof TransactionDate that)) {
            return false;
        }
        return value.equals(that.value);
    }

    @Override
    public int hashCode() {
        return Objects.hash(value);
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
