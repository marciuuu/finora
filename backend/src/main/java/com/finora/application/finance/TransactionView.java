package com.finora.application.finance;

import com.finora.domain.finance.Category;
import com.finora.domain.finance.Transaction;
import com.finora.domain.finance.TransactionType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record TransactionView(
        UUID id,
        TransactionType type,
        String amount,
        String currency,
        TransactionCategoryView category,
        LocalDate occurredAt,
        String description,
        Instant createdAt,
        Instant updatedAt
) {

    public static TransactionView from(Transaction transaction, Category category) {
        return new TransactionView(
                transaction.id(),
                transaction.type(),
                transaction.money().toPlainString(),
                transaction.money().currency().name(),
                TransactionCategoryView.from(category),
                transaction.occurredAt().value(),
                transaction.description(),
                transaction.createdAt(),
                transaction.updatedAt()
        );
    }
}
