package com.finora.domain.finance;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.List;

public record DashboardSummary(
        YearMonth month,
        CurrencyCode currency,
        BigDecimal totalIncome,
        BigDecimal totalExpense,
        BigDecimal balance,
        List<CategoryExpenseSummary> expensesByCategory
) {

    private static final int DISPLAY_SCALE = 2;
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");
    private static final RoundingMode ROUNDING_MODE = Money.ROUNDING_MODE;

    public DashboardSummary {
        if (month == null) {
            throw new IllegalArgumentException("Dashboard month must not be null.");
        }
        if (currency == null) {
            throw new IllegalArgumentException("Dashboard currency must not be null.");
        }
        if (totalIncome == null || totalIncome.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Total income must be non-negative.");
        }
        if (totalExpense == null || totalExpense.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Total expense must be non-negative.");
        }
        if (balance == null) {
            throw new IllegalArgumentException("Balance must not be null.");
        }
        expensesByCategory = expensesByCategory == null ? List.of() : List.copyOf(expensesByCategory);
    }

    public static DashboardSummary of(
            YearMonth month,
            MonthlyTotals totals,
            List<CategoryExpenseTotal> rawCategoryExpenses
    ) {
        if (totals == null) {
            throw new IllegalArgumentException("Monthly totals must not be null.");
        }
        BigDecimal normalizedIncome = totals.totalIncome().setScale(DISPLAY_SCALE, ROUNDING_MODE);
        BigDecimal normalizedExpense = totals.totalExpense().setScale(DISPLAY_SCALE, ROUNDING_MODE);
        BigDecimal balance = normalizedIncome.subtract(normalizedExpense)
                .setScale(DISPLAY_SCALE, ROUNDING_MODE);

        List<CategoryExpenseSummary> breakdown = buildCategoryBreakdown(rawCategoryExpenses, normalizedExpense);
        return new DashboardSummary(
                month,
                CurrencyCode.BRL,
                normalizedIncome,
                normalizedExpense,
                balance,
                breakdown
        );
    }

    private static List<CategoryExpenseSummary> buildCategoryBreakdown(
            List<CategoryExpenseTotal> rawCategoryExpenses,
            BigDecimal totalExpense
    ) {
        if (rawCategoryExpenses == null || rawCategoryExpenses.isEmpty()) {
            return List.of();
        }
        return rawCategoryExpenses.stream()
                .map(item -> toCategorySummary(item, totalExpense))
                .toList();
    }

    private static CategoryExpenseSummary toCategorySummary(
            CategoryExpenseTotal item,
            BigDecimal totalExpense
    ) {
        BigDecimal scaledTotal = item.total().setScale(DISPLAY_SCALE, ROUNDING_MODE);
        BigDecimal percentage = totalExpense.compareTo(BigDecimal.ZERO) > 0
                ? scaledTotal.multiply(ONE_HUNDRED).divide(totalExpense, DISPLAY_SCALE, ROUNDING_MODE)
                : BigDecimal.ZERO.setScale(DISPLAY_SCALE, ROUNDING_MODE);
        return new CategoryExpenseSummary(
                item.categoryId(),
                item.categoryName(),
                item.iconKey(),
                scaledTotal,
                percentage
        );
    }
}
