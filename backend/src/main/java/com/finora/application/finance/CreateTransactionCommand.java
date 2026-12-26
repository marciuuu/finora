package com.finora.application.finance;

import java.util.UUID;

public record CreateTransactionCommand(
        UUID userId,
        String idempotencyKey,
        String type,
        String amount,
        String categoryId,
        String occurredAt,
        String description
) {
}
