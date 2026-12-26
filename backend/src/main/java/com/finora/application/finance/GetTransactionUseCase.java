package com.finora.application.finance;

import com.finora.domain.finance.Category;
import com.finora.domain.finance.CategoryRepository;
import com.finora.domain.finance.Transaction;
import com.finora.domain.finance.TransactionRepository;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class GetTransactionUseCase {

    private final TransactionRepository transactionRepository;
    private final CategoryRepository categoryRepository;

    public GetTransactionUseCase(
            TransactionRepository transactionRepository,
            CategoryRepository categoryRepository
    ) {
        this.transactionRepository = Objects.requireNonNull(transactionRepository, "transactionRepository must not be null.");
        this.categoryRepository = Objects.requireNonNull(categoryRepository, "categoryRepository must not be null.");
    }

    public TransactionView execute(UUID userId, UUID transactionId) {
        Transaction transaction = transactionRepository.findActiveByIdAndUserId(transactionId, userId)
                .orElseThrow(TransactionNotFoundException::new);
        Category category = categoryRepository.findByIdForUser(transaction.categoryId(), userId)
                .orElseThrow(() -> new IllegalStateException(
                        "Category not found for transaction " + transaction.id()
                ));
        return TransactionView.from(transaction, category);
    }
}
