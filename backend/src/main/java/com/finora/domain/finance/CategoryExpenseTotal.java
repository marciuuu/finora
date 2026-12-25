package com.finora.domain.finance;

import java.math.BigDecimal;
import java.util.UUID;

public record CategoryExpenseTotal(
        UUID categoryId,
        String categoryName,
        String iconKey,
        BigDecimal total
) {

    public CategoryExpenseTotal {
        if (categoryId == null) {
            throw new IllegalArgumentException("Category id must not be null.");
        }
        if (categoryName == null || categoryName.isBlank()) {
            throw new IllegalArgumentException("Category name must not be blank.");
        }
        if (iconKey == null || iconKey.isBlank()) {
            throw new IllegalArgumentException("Category iconKey must not be blank.");
        }
        if (total == null || total.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Category expense total must be non-negative.");
        }
    }
}
