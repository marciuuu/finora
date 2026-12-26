package com.finora.domain.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TransactionSearchCriteriaTest {

    private static final UUID USER_ID = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID CATEGORY_ID = UUID.fromString("10000000-0000-4000-8000-000000000001");

    @Test
    void acceptsValidBoundaryValuesAndComputesLongOffsetWithoutOverflow() {
        LocalDate sameDay = LocalDate.of(2026, 4, 12);

        TransactionSearchCriteria minBoundary = new TransactionSearchCriteria(
                USER_ID, sameDay, sameDay, CATEGORY_ID, TransactionType.EXPENSE, 0, 1
        );
        TransactionSearchCriteria maxBoundary = new TransactionSearchCriteria(
                USER_ID, null, sameDay, null, null, 3, TransactionSearchCriteria.MAX_PAGE_SIZE
        );
        TransactionSearchCriteria largePage = new TransactionSearchCriteria(
                USER_ID, sameDay, null, null, TransactionType.INCOME, 100_000_000, 50
        );

        assertThat(minBoundary.offset()).isZero();
        assertThat(maxBoundary.offset()).isEqualTo(150L);
        assertThat(largePage.offset()).isEqualTo(5_000_000_000L);
    }

    @Test
    void rejectsNullUserNegativePageOutOfRangeSizeAndInvertedDateRange() {
        LocalDate from = LocalDate.of(2026, 4, 20);
        LocalDate to = LocalDate.of(2026, 4, 10);

        assertThatThrownBy(() -> new TransactionSearchCriteria(null, null, null, null, null, 0, 20))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TransactionSearchCriteria(USER_ID, null, null, null, null, -1, 20))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TransactionSearchCriteria(USER_ID, null, null, null, null, 0, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TransactionSearchCriteria(USER_ID, null, null, null, null, 0, 51))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TransactionSearchCriteria(USER_ID, from, to, null, null, 0, 20))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
