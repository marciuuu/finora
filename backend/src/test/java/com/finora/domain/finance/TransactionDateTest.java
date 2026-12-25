package com.finora.domain.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class TransactionDateTest {

    private static final Clock FIXED_UTC_CLOCK = Clock.fixed(
            Instant.parse("2026-04-12T15:00:00Z"),
            ZoneOffset.UTC
    );

    @Test
    void acceptsTodayAndPlusOneDayUtcToleranceAndMinDate() {
        TransactionDate today = TransactionDate.of(LocalDate.of(2026, 4, 12), FIXED_UTC_CLOCK);
        TransactionDate tomorrowUtc = TransactionDate.of(LocalDate.of(2026, 4, 13), FIXED_UTC_CLOCK);
        TransactionDate minDate = TransactionDate.of(LocalDate.of(2000, 1, 1), FIXED_UTC_CLOCK);

        assertThat(today.value()).isEqualTo(LocalDate.of(2026, 4, 12));
        assertThat(tomorrowUtc.value()).isEqualTo(LocalDate.of(2026, 4, 13));
        assertThat(minDate.value()).isEqualTo(LocalDate.of(2000, 1, 1));
    }

    @Test
    void rejectsFutureDateBeyondPlusOneDayUtcTolerance() {
        LocalDate twoDaysAhead = LocalDate.of(2026, 4, 14);

        assertThatThrownBy(() -> TransactionDate.of(twoDaysAhead, FIXED_UTC_CLOCK))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsDateBeforeYear2000() {
        LocalDate beforeMin = LocalDate.of(1999, 12, 31);

        assertThatThrownBy(() -> TransactionDate.of(beforeMin, FIXED_UTC_CLOCK))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsNullDate() {
        assertThatThrownBy(() -> TransactionDate.of(null, FIXED_UTC_CLOCK))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TransactionDate.fromPersistence(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void fromPersistenceAcceptsValidHistoricalDateAndRejectsBefore2000() {
        TransactionDate historical = TransactionDate.fromPersistence(LocalDate.of(2020, 5, 10));
        assertThat(historical.value()).isEqualTo(LocalDate.of(2020, 5, 10));

        assertThatThrownBy(() -> TransactionDate.fromPersistence(LocalDate.of(1999, 12, 31)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void evaluatesUpperBoundaryInUtcRegardlessOfClockZoneAndRejectsNullClock() {
        // 2026-04-12T23:30:00Z is still 2026-04-12 in America/Sao_Paulo (-03:00),
        // and in UTC it is 2026-04-12 -> max allowed is 2026-04-13.
        Clock saoPauloClock = Clock.fixed(
                Instant.parse("2026-04-12T23:30:00Z"),
                ZoneId.of("America/Sao_Paulo")
        );

        TransactionDate accepted = TransactionDate.of(LocalDate.of(2026, 4, 13), saoPauloClock);
        assertThat(accepted.value()).isEqualTo(LocalDate.of(2026, 4, 13));
        assertThat(accepted).isEqualTo(TransactionDate.fromPersistence(LocalDate.of(2026, 4, 13)));
        assertThat(accepted.hashCode()).isEqualTo(TransactionDate.fromPersistence(LocalDate.of(2026, 4, 13)).hashCode());
        assertThat(accepted.toString()).isEqualTo("2026-04-13");

        assertThatThrownBy(() -> TransactionDate.of(LocalDate.of(2026, 4, 14), saoPauloClock))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TransactionDate.of(LocalDate.of(2026, 4, 12), null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
