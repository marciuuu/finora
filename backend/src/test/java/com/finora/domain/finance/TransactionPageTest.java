package com.finora.domain.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TransactionPageTest {

    private static final Instant NOW = Instant.parse("2026-04-12T15:30:00Z");

    @Test
    void computesTotalPagesAccuratelyAtExactAndOverflowBoundaries() {
        TransactionPage empty = TransactionPage.of(null, 0, 20, 0);
        TransactionPage single = TransactionPage.of(List.of(), 0, 20, 1);
        TransactionPage exact = TransactionPage.of(List.of(), 0, 20, 20);
        TransactionPage overflow = TransactionPage.of(List.of(), 0, 20, 21);

        assertThat(empty.items()).isEmpty();
        assertThat(empty.totalPages()).isZero();
        assertThat(single.totalPages()).isEqualTo(1);
        assertThat(exact.totalPages()).isEqualTo(1);
        assertThat(overflow.totalPages()).isEqualTo(2);
    }

    @Test
    void copiesItemsDefensivelyAndRejectsNegativeOrZeroInvalidPaginationMetadata() {
        Transaction tx = new Transaction(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                TransactionType.EXPENSE,
                Money.of("10.00"),
                TransactionDate.fromPersistence(LocalDate.of(2026, 4, 12)),
                "Café",
                NOW,
                NOW,
                null
        );
        List<Transaction> mutable = new ArrayList<>();
        mutable.add(tx);

        TransactionPage page = TransactionPage.of(mutable, 0, 10, 1);
        mutable.clear();

        assertThat(page.items()).containsExactly(tx);
        assertThatThrownBy(() -> page.items().add(tx))
                .isInstanceOf(UnsupportedOperationException.class);

        assertThatThrownBy(() -> new TransactionPage(List.of(), -1, 10, 0, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TransactionPage(List.of(), 0, 0, 0, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TransactionPage(List.of(), 0, 10, -1, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TransactionPage(List.of(), 0, 10, 0, -1))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
