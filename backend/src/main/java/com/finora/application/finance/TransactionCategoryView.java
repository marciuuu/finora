package com.finora.application.finance;

import com.finora.domain.finance.Category;
import java.util.UUID;

public record TransactionCategoryView(
        UUID id,
        String name,
        String iconKey
) {

    public static TransactionCategoryView from(Category category) {
        return new TransactionCategoryView(category.id(), category.name(), category.iconKey());
    }
}
