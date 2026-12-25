package com.finora.domain.finance;

import java.time.Instant;
import java.util.UUID;

public record Category(
        UUID id,
        UUID userId,
        String name,
        String slug,
        CategoryType type,
        String iconKey,
        boolean isSystem,
        Instant createdAt,
        Instant updatedAt
) {

    private static final int MAX_NAME_LENGTH = 60;
    private static final int MAX_SLUG_LENGTH = 60;
    private static final int MAX_ICON_KEY_LENGTH = 40;

    public Category {
        if (id == null) {
            throw new IllegalArgumentException("Category id must not be null.");
        }
        name = requireNormalizedText(name, MAX_NAME_LENGTH, "Category name");
        slug = requireNormalizedText(slug, MAX_SLUG_LENGTH, "Category slug");
        iconKey = requireNormalizedText(iconKey, MAX_ICON_KEY_LENGTH, "Category iconKey");
        if (type == null) {
            throw new IllegalArgumentException("Category type must not be null.");
        }
        if ((isSystem && userId != null) || (!isSystem && userId == null)) {
            throw new IllegalArgumentException("Category system ownership invariant violated.");
        }
        if (createdAt == null || updatedAt == null) {
            throw new IllegalArgumentException("Category audit timestamps must not be null.");
        }
    }

    public boolean isCompatibleWith(TransactionType transactionType) {
        return type.supports(transactionType);
    }

    private static String requireNormalizedText(String raw, int maxLength, String fieldName) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException(fieldName + " must not be blank.");
        }
        String trimmed = raw.trim();
        if (trimmed.length() > maxLength) {
            throw new IllegalArgumentException(fieldName + " exceeds max length of " + maxLength + ".");
        }
        return trimmed;
    }
}
