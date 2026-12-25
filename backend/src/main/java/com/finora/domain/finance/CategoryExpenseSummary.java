package com.finora.domain.finance;

import java.math.BigDecimal;
import java.util.UUID;

public record CategoryExpenseSummary(
        UUID categoryId,
        String categoryName,
        String iconKey,
        BigDecimal total,
        BigDecimal percentage
) {
}
