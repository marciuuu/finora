package com.finora.domain.finance;

public enum CategoryType {
    EXPENSE,
    INCOME,
    BOTH;

    public boolean supports(TransactionType transactionType) {
        if (transactionType == null) {
            return false;
        }
        return this == BOTH
                || (this == EXPENSE && transactionType == TransactionType.EXPENSE)
                || (this == INCOME && transactionType == TransactionType.INCOME);
    }
}
