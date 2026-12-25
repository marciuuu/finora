package com.finora.domain.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DashboardSummaryTest {

    @Test
    void calculatesExactBalanceAndHalfEvenPercentages() {
        UUID foodId = UUID.randomUUID();
        UUID transportId = UUID.randomUUID();
        UUID healthId = UUID.randomUUID();

        DashboardSummary summary = DashboardSummary.of(
                YearMonth.of(2026, 4),
                new MonthlyTotals(new BigDecimal("3200.00"), new BigDecimal("1450.50")),
                List.of(
                        new CategoryExpenseTotal(foodId, "Alimentação", "utensils", new BigDecimal("620.00")),
                        new CategoryExpenseTotal(transportId, "Transporte", "car", new BigDecimal("415.25")),
                        new CategoryExpenseTotal(healthId, "Saúde", "heart-pulse", new BigDecimal("415.25"))
                )
        );

        assertThat(summary.currency()).isEqualTo(CurrencyCode.BRL);
        assertThat(summary.totalIncome()).isEqualByComparingTo("3200.00");
        assertThat(summary.totalExpense()).isEqualByComparingTo("1450.50");
        assertThat(summary.balance()).isEqualByComparingTo("1749.50");
        assertThat(summary.expensesByCategory()).hasSize(3);
        assertThat(summary.expensesByCategory().get(0).percentage()).isEqualByComparingTo("42.74");
    }

    @Test
    void handlesEmptyMonthAndNegativeBalance() {
        DashboardSummary emptyMonth = DashboardSummary.of(
                YearMonth.of(2026, 4),
                new MonthlyTotals(BigDecimal.ZERO, BigDecimal.ZERO),
                List.of()
        );
        assertThat(emptyMonth.totalIncome()).isEqualByComparingTo("0.00");
        assertThat(emptyMonth.totalExpense()).isEqualByComparingTo("0.00");
        assertThat(emptyMonth.balance()).isEqualByComparingTo("0.00");
        assertThat(emptyMonth.expensesByCategory()).isEmpty();

        DashboardSummary deficit = DashboardSummary.of(
                YearMonth.of(2026, 4),
                new MonthlyTotals(new BigDecimal("100.00"), new BigDecimal("250.75")),
                List.of()
        );
        assertThat(deficit.balance()).isEqualByComparingTo("-150.75");
    }

    @Test
    void rejectsNegativeIncomeOrExpenseTotals() {
        assertThatThrownBy(() -> new MonthlyTotals(new BigDecimal("-1.00"), BigDecimal.ZERO))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> new MonthlyTotals(BigDecimal.ZERO, new BigDecimal("-0.01")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void appliesHalfEvenRoundingForExactHalfwayCategoryPercentages() {
        // 250.10 / 2000.00 * 100 = 12.505 -> 12.50 (HALF_EVEN)
        // 250.30 / 2000.00 * 100 = 12.515 -> 12.52 (HALF_EVEN)
        DashboardSummary summary = DashboardSummary.of(
                YearMonth.of(2026, 4),
                new MonthlyTotals(BigDecimal.ZERO, new BigDecimal("2000.00")),
                List.of(
                        new CategoryExpenseTotal(UUID.randomUUID(), "Cat A", "tag", new BigDecimal("250.10")),
                        new CategoryExpenseTotal(UUID.randomUUID(), "Cat B", "tag", new BigDecimal("250.30"))
                )
        );

        assertThat(summary.expensesByCategory().get(0).percentage()).isEqualByComparingTo("12.50");
        assertThat(summary.expensesByCategory().get(1).percentage()).isEqualByComparingTo("12.52");
        assertThatThrownBy(() -> summary.expensesByCategory().clear())
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void handlesZeroTotalExpenseWithCategoryEntriesAndValidatesNullAndInvalidCategoryTotals() {
        DashboardSummary zeroTotal = DashboardSummary.of(
                YearMonth.of(2026, 4),
                new MonthlyTotals(BigDecimal.ZERO, BigDecimal.ZERO),
                List.of(new CategoryExpenseTotal(UUID.randomUUID(), "Zerada", "tag", BigDecimal.ZERO))
        );
        assertThat(zeroTotal.expensesByCategory().get(0).percentage()).isEqualByComparingTo("0.00");

        DashboardSummary nullCategories = DashboardSummary.of(
                YearMonth.of(2026, 4),
                new MonthlyTotals(new BigDecimal("10.00"), BigDecimal.ZERO),
                null
        );
        assertThat(nullCategories.expensesByCategory()).isEmpty();

        assertThatThrownBy(() -> DashboardSummary.of(YearMonth.of(2026, 4), null, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> DashboardSummary.of(null, new MonthlyTotals(BigDecimal.ZERO, BigDecimal.ZERO), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CategoryExpenseTotal(null, "Food", "utensils", BigDecimal.TEN))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CategoryExpenseTotal(UUID.randomUUID(), " ", "utensils", BigDecimal.TEN))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CategoryExpenseTotal(UUID.randomUUID(), "Food", " ", BigDecimal.TEN))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CategoryExpenseTotal(UUID.randomUUID(), "Food", "utensils", new BigDecimal("-0.01")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
