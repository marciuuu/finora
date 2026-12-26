package com.finora.application.finance;

import java.util.List;

public record TransactionPageView(
        List<TransactionView> items,
        int page,
        int size,
        long totalElements,
        int totalPages
) {

    public TransactionPageView {
        items = items == null ? List.of() : List.copyOf(items);
    }
}
