package com.finora.infrastructure.web.finance;

public record CreateTransactionRequest(
        String type,
        String amount,
        String categoryId,
        String occurredAt,
        String description
) {
}
