package com.finora.application.finance;

import java.util.UUID;

public record UpdateTransactionCommand(
        UUID userId,
        UUID transactionId,
        FieldPatch<String> type,
        FieldPatch<String> amount,
        FieldPatch<String> categoryId,
        FieldPatch<String> occurredAt,
        FieldPatch<String> description
) {
}
