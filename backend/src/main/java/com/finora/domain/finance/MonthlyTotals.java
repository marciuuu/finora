package com.finora.domain.finance;

import java.math.BigDecimal;

public record MonthlyTotals(BigDecimal totalIncome, BigDecimal totalExpense) {

    public MonthlyTotals {
        if (totalIncome == null || totalIncome.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Total income must be non-negative.");
        }
        if (totalExpense == null || totalExpense.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Total expense must be non-negative.");
        }
    }
}
