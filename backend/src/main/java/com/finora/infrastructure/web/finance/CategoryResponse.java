package com.finora.infrastructure.web.finance;

import com.finora.domain.finance.Category;
import java.util.UUID;

public record CategoryResponse(
        UUID id,
        String name,
        String slug,
        String type,
        String iconKey,
        boolean isSystem
) {

    public static CategoryResponse from(Category category) {
        return new CategoryResponse(
                category.id(),
                category.name(),
                category.slug(),
                category.type().name(),
                category.iconKey(),
                category.isSystem()
        );
    }
}
