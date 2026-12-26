package com.finora.application.finance;

import java.util.UUID;

public record ListTransactionsQuery(
        UUID userId,
        String from,
        String to,
        String categoryId,
        String type,
        Integer page,
        Integer size
) {
}
