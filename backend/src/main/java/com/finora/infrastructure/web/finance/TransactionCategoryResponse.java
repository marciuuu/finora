package com.finora.infrastructure.web.finance;

import com.finora.application.finance.TransactionCategoryView;
import java.util.UUID;

public record TransactionCategoryResponse(
        UUID id,
        String name,
        String iconKey
) {

    public static TransactionCategoryResponse from(TransactionCategoryView view) {
        return new TransactionCategoryResponse(view.id(), view.name(), view.iconKey());
    }
}
