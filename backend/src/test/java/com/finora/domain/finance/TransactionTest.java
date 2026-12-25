package com.finora.domain.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TransactionTest {

    private static final Instant NOW = Instant.parse("2026-04-12T15:30:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final UUID USER_A = UUID.fromString("00000000-0000-4000-8000-00000000000a");
    private static final UUID USER_B = UUID.fromString("00000000-0000-4000-8000-00000000000b");

    @Test
    void createsTransactionWithNormalizedDescriptionAndCompatibleCategory() {
        Category category = systemCategory(CategoryType.EXPENSE);
        TransactionDraft draft = new TransactionDraft(
                UUID.randomUUID(),
                USER_A,
                category,
                TransactionType.EXPENSE,
                Money.of("45.90"),
                TransactionDate.of(LocalDate.of(2026, 4, 12), FIXED_CLOCK),
                "  Almoço  "
        );

        Transaction transaction = Transaction.create(draft, NOW);

        assertThat(transaction.description()).isEqualTo("Almoço");
        assertThat(transaction.isActive()).isTrue();
        assertThat(transaction.deletedAt()).isNull();
    }

    @Test
    void normalizesBlankDescriptionToNullAndRejectsOver200Chars() {
        Category category = systemCategory(CategoryType.BOTH);
        TransactionDraft blankDescDraft = new TransactionDraft(
                UUID.randomUUID(),
                USER_A,
                category,
                TransactionType.INCOME,
                Money.of("100.00"),
                TransactionDate.of(LocalDate.of(2026, 4, 12), FIXED_CLOCK),
                "   "
        );
        Transaction transaction = Transaction.create(blankDescDraft, NOW);
        assertThat(transaction.description()).isNull();

        TransactionDraft tooLongDraft = new TransactionDraft(
                UUID.randomUUID(),
                USER_A,
                category,
                TransactionType.INCOME,
                Money.of("100.00"),
                TransactionDate.of(LocalDate.of(2026, 4, 12), FIXED_CLOCK),
                "a".repeat(201)
        );
        assertThatThrownBy(() -> Transaction.create(tooLongDraft, NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsIncompatibleCategoryType() {
        Category incomeCategory = systemCategory(CategoryType.INCOME);
        TransactionDraft draft = new TransactionDraft(
                UUID.randomUUID(),
                USER_A,
                incomeCategory,
                TransactionType.EXPENSE,
                Money.of("50.00"),
                TransactionDate.of(LocalDate.of(2026, 4, 12), FIXED_CLOCK),
                "Mercado"
        );

        assertThatThrownBy(() -> Transaction.create(draft, NOW))
                .isInstanceOf(IncompatibleCategoryTypeException.class);
    }

    @Test
    void softDeleteMarksDeletedAtAndPreventsFurtherMutationsOrOtherUserAccess() {
        Category category = systemCategory(CategoryType.EXPENSE);
        Transaction transaction = Transaction.create(
                new TransactionDraft(
                        UUID.randomUUID(),
                        USER_A,
                        category,
                        TransactionType.EXPENSE,
                        Money.of("30.00"),
                        TransactionDate.of(LocalDate.of(2026, 4, 12), FIXED_CLOCK),
                        "Café"
                ),
                NOW
        );

        Instant later = NOW.plusSeconds(60);
        assertThatThrownBy(() -> transaction.softDelete(USER_B, later))
                .isInstanceOf(IllegalStateException.class);

        Transaction deleted = transaction.softDelete(USER_A, later);
        assertThat(deleted.isActive()).isFalse();
        assertThat(deleted.deletedAt()).isEqualTo(later);

        assertThatThrownBy(() -> deleted.softDelete(USER_A, later.plusSeconds(10)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void updateEnforcesOwnershipActiveStateAndCategoryCompatibility() {
        Category expenseCategory = systemCategory(CategoryType.EXPENSE);
        Category incomeCategory = systemCategory(CategoryType.INCOME);
        Transaction original = Transaction.create(
                new TransactionDraft(
                        UUID.randomUUID(),
                        USER_A,
                        expenseCategory,
                        TransactionType.EXPENSE,
                        Money.of("30.00"),
                        TransactionDate.of(LocalDate.of(2026, 4, 12), FIXED_CLOCK),
                        "Café"
                ),
                NOW
        );

        Instant later = NOW.plusSeconds(120);
        Transaction updated = original.update(
                new TransactionDraft(
                        original.id(),
                        USER_A,
                        incomeCategory,
                        TransactionType.INCOME,
                        Money.of("150.00"),
                        TransactionDate.of(LocalDate.of(2026, 4, 12), FIXED_CLOCK),
                        "Reembolso"
                ),
                later
        );
        assertThat(updated.type()).isEqualTo(TransactionType.INCOME);
        assertThat(updated.money().toPlainString()).isEqualTo("150.00");
        assertThat(updated.description()).isEqualTo("Reembolso");
        assertThat(updated.updatedAt()).isEqualTo(later);

        TransactionDraft incompatibleUpdate = new TransactionDraft(
                original.id(),
                USER_A,
                incomeCategory,
                TransactionType.EXPENSE,
                Money.of("50.00"),
                TransactionDate.of(LocalDate.of(2026, 4, 12), FIXED_CLOCK),
                "Inválido"
        );
        assertThatThrownBy(() -> original.update(incompatibleUpdate, later))
                .isInstanceOf(IncompatibleCategoryTypeException.class);

        TransactionDraft nonOwnerUpdate = new TransactionDraft(
                original.id(),
                USER_B,
                expenseCategory,
                TransactionType.EXPENSE,
                Money.of("50.00"),
                TransactionDate.of(LocalDate.of(2026, 4, 12), FIXED_CLOCK),
                "Outro usuário"
        );
        assertThatThrownBy(() -> original.update(nonOwnerUpdate, later))
                .isInstanceOf(IllegalStateException.class);

        Transaction deleted = original.softDelete(USER_A, later);
        TransactionDraft updateAfterDelete = new TransactionDraft(
                original.id(),
                USER_A,
                expenseCategory,
                TransactionType.EXPENSE,
                Money.of("40.00"),
                TransactionDate.of(LocalDate.of(2026, 4, 12), FIXED_CLOCK),
                "Após delete"
        );
        assertThatThrownBy(() -> deleted.update(updateAfterDelete, later.plusSeconds(10)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void acceptsDescriptionAtExact200CharBoundaryAndRejectsNullDraftOrDeleteTimestamp() {
        Category category = systemCategory(CategoryType.EXPENSE);
        String exact200 = "x".repeat(200);
        Transaction transaction = Transaction.create(
                new TransactionDraft(
                        UUID.randomUUID(),
                        USER_A,
                        category,
                        TransactionType.EXPENSE,
                        Money.of("10.00"),
                        TransactionDate.of(LocalDate.of(2026, 4, 12), FIXED_CLOCK),
                        "  " + exact200 + "  "
                ),
                NOW
        );
        assertThat(transaction.description()).hasSize(200).isEqualTo(exact200);

        assertThatThrownBy(() -> Transaction.create(null, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> transaction.softDelete(null, NOW.plusSeconds(5)))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> transaction.softDelete(USER_A, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private Category systemCategory(CategoryType type) {
        return new Category(
                UUID.randomUUID(),
                null,
                "Categoria Teste",
                "categoria-teste",
                type,
                "tag",
                true,
                NOW,
                NOW
        );
    }
}
