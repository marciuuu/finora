package com.finora.domain.finance;

import java.util.List;

public record TransactionPage(
        List<Transaction> items,
        int page,
        int size,
        long totalElements,
        int totalPages
) {

    public TransactionPage {
        items = items == null ? List.of() : List.copyOf(items);
        if (page < 0) {
            throw new IllegalArgumentException("Page must be greater than or equal to zero.");
        }
        if (size < 1) {
            throw new IllegalArgumentException("Size must be greater than zero.");
        }
        if (totalElements < 0) {
            throw new IllegalArgumentException("Total elements must not be negative.");
        }
        if (totalPages < 0) {
            throw new IllegalArgumentException("Total pages must not be negative.");
        }
    }

    public static TransactionPage of(List<Transaction> items, int page, int size, long totalElements) {
        int totalPages = totalElements == 0 ? 0 : (int) ((totalElements + size - 1) / size);
        return new TransactionPage(items, page, size, totalElements, totalPages);
    }
}
