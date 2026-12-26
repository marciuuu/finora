package com.finora.infrastructure.web.finance;

import com.finora.domain.finance.CategoryExpenseSummary;
import java.util.UUID;

public record CategoryExpenseSummaryResponse(
        UUID categoryId,
        String categoryName,
        String iconKey,
        String total,
        String percentage
) {

    public static CategoryExpenseSummaryResponse from(CategoryExpenseSummary summary) {
        return new CategoryExpenseSummaryResponse(
                summary.categoryId(),
                summary.categoryName(),
                summary.iconKey(),
                summary.total().toPlainString(),
                summary.percentage().toPlainString()
        );
    }
}
