package com.finora.domain.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CategoryTest {

    private static final Instant NOW = Instant.parse("2026-04-12T12:00:00Z");

    @Test
    void systemCategoryValidatesOwnershipAndTypeCompatibility() {
        Category expenseCategory = new Category(
                UUID.randomUUID(),
                null,
                "Alimentação",
                "alimentacao",
                CategoryType.EXPENSE,
                "utensils",
                true,
                NOW,
                NOW
        );
        Category bothCategory = new Category(
                UUID.randomUUID(),
                null,
                "Outros",
                "outros",
                CategoryType.BOTH,
                "tag",
                true,
                NOW,
                NOW
        );

        assertThat(expenseCategory.isCompatibleWith(TransactionType.EXPENSE)).isTrue();
        assertThat(expenseCategory.isCompatibleWith(TransactionType.INCOME)).isFalse();
        assertThat(bothCategory.isCompatibleWith(TransactionType.EXPENSE)).isTrue();
        assertThat(bothCategory.isCompatibleWith(TransactionType.INCOME)).isTrue();
    }

    @Test
    void rejectsInconsistentSystemOwnership() {
        assertThatThrownBy(() -> new Category(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "Alimentação",
                "alimentacao",
                CategoryType.EXPENSE,
                "utensils",
                true,
                NOW,
                NOW
        )).isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> new Category(
                UUID.randomUUID(),
                null,
                "Custom",
                "custom",
                CategoryType.EXPENSE,
                "tag",
                false,
                NOW,
                NOW
        )).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void incomeCategoryAndCustomCategoryValidateCompatibilityAndBoundaries() {
        Category incomeCategory = new Category(
                UUID.randomUUID(),
                null,
                "  Salário  ",
                "  salario  ",
                CategoryType.INCOME,
                "  wallet  ",
                true,
                NOW,
                NOW
        );
        assertThat(incomeCategory.name()).isEqualTo("Salário");
        assertThat(incomeCategory.slug()).isEqualTo("salario");
        assertThat(incomeCategory.iconKey()).isEqualTo("wallet");
        assertThat(incomeCategory.isCompatibleWith(TransactionType.INCOME)).isTrue();
        assertThat(incomeCategory.isCompatibleWith(TransactionType.EXPENSE)).isFalse();
        assertThat(incomeCategory.isCompatibleWith(null)).isFalse();

        Category customCategory = new Category(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "a".repeat(60),
                "b".repeat(60),
                CategoryType.BOTH,
                "c".repeat(40),
                false,
                NOW,
                NOW
        );
        assertThat(customCategory.isSystem()).isFalse();
        assertThat(customCategory.userId()).isNotNull();
    }

    @Test
    void rejectsNullRequiredFieldsBlankTextAndLengthOverflows() {
        UUID id = UUID.randomUUID();

        assertThatThrownBy(() -> new Category(null, null, "Food", "food", CategoryType.EXPENSE, "tag", true, NOW, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Category(id, null, "   ", "food", CategoryType.EXPENSE, "tag", true, NOW, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Category(id, null, "a".repeat(61), "food", CategoryType.EXPENSE, "tag", true, NOW, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Category(id, null, "Food", "b".repeat(61), CategoryType.EXPENSE, "tag", true, NOW, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Category(id, null, "Food", "food", CategoryType.EXPENSE, "c".repeat(41), true, NOW, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Category(id, null, "Food", "food", null, "tag", true, NOW, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Category(id, null, "Food", "food", CategoryType.EXPENSE, "tag", true, null, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Category(id, null, "Food", "food", CategoryType.EXPENSE, "tag", true, NOW, null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
