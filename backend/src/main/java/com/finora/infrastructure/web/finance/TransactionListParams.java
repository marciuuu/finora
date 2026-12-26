package com.finora.infrastructure.web.finance;

public record TransactionListParams(
        String from,
        String to,
        String categoryId,
        String type,
        Integer page,
        Integer size
) {
}
