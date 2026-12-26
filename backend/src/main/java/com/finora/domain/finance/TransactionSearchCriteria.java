package com.finora.domain.finance;

import java.time.LocalDate;
import java.util.UUID;

public record TransactionSearchCriteria(
        UUID userId,
        LocalDate from,
        LocalDate to,
        UUID categoryId,
        TransactionType type,
        int page,
        int size
) {

    public static final int DEFAULT_PAGE = 0;
    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 50;

    public TransactionSearchCriteria {
        if (userId == null) {
            throw new IllegalArgumentException("User id must not be null.");
        }
        if (page < 0) {
            throw new IllegalArgumentException("Page must be greater than or equal to zero.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("Size must be between 1 and " + MAX_PAGE_SIZE + ".");
        }
        if (from != null && to != null && from.isAfter(to)) {
            throw new IllegalArgumentException("Start date must not be after end date.");
        }
    }

    public long offset() {
        return (long) page * size;
    }
}
