package com.finora.infrastructure.web.finance;

import com.finora.application.finance.TransactionView;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record TransactionResponse(
        UUID id,
        String type,
        String amount,
        String currency,
        TransactionCategoryResponse category,
        LocalDate occurredAt,
        String description,
        Instant createdAt,
        Instant updatedAt
) {

    public static TransactionResponse from(TransactionView view) {
        return new TransactionResponse(
                view.id(),
                view.type().name(),
                view.amount(),
                view.currency(),
                TransactionCategoryResponse.from(view.category()),
                view.occurredAt(),
                view.description(),
                view.createdAt(),
                view.updatedAt()
        );
    }
}
