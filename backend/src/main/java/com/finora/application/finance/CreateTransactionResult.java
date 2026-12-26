package com.finora.application.finance;

public record CreateTransactionResult(
        TransactionView transaction,
        boolean replayed
) {
}
