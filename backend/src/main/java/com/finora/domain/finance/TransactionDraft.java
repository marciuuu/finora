package com.finora.domain.finance;

import java.util.UUID;

public record TransactionDraft(
        UUID id,
        UUID userId,
        Category category,
        TransactionType type,
        Money money,
        TransactionDate occurredAt,
        String description
) {
}
