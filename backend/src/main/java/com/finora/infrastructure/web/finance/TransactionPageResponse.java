package com.finora.infrastructure.web.finance;

import com.finora.application.finance.TransactionPageView;
import java.util.List;

public record TransactionPageResponse(
        List<TransactionResponse> items,
        int page,
        int size,
        long totalElements,
        int totalPages
) {

    public static TransactionPageResponse from(TransactionPageView view) {
        List<TransactionResponse> responses = view.items().stream()
                .map(TransactionResponse::from)
                .toList();
        return new TransactionPageResponse(
                responses,
                view.page(),
                view.size(),
                view.totalElements(),
                view.totalPages()
        );
    }
}
