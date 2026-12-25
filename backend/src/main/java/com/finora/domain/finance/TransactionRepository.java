package com.finora.domain.finance;

import java.util.Optional;
import java.util.UUID;

public interface TransactionRepository {

    Transaction save(Transaction transaction);

    Optional<Transaction> findActiveByIdAndUserId(UUID id, UUID userId);
}
