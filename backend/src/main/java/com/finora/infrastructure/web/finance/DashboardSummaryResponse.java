package com.finora.infrastructure.web.finance;

import com.finora.domain.finance.DashboardSummary;
import java.util.List;

public record DashboardSummaryResponse(
        String month,
        String currency,
        String totalIncome,
        String totalExpense,
        String balance,
        List<CategoryExpenseSummaryResponse> expensesByCategory
) {

    public static DashboardSummaryResponse from(DashboardSummary summary) {
        List<CategoryExpenseSummaryResponse> categoryResponses = summary.expensesByCategory().stream()
                .map(CategoryExpenseSummaryResponse::from)
                .toList();
        return new DashboardSummaryResponse(
                summary.month().toString(),
                summary.currency().name(),
                summary.totalIncome().toPlainString(),
                summary.totalExpense().toPlainString(),
                summary.balance().toPlainString(),
                categoryResponses
        );
    }
}
