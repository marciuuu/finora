package com.finora.domain.finance;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface TransactionRepository {

    Transaction save(Transaction transaction);

    Optional<Transaction> findActiveByIdAndUserId(UUID id, UUID userId);

    Optional<Transaction> findActiveByIdAndUserIdForUpdate(UUID id, UUID userId);

    TransactionPage findActivePage(TransactionSearchCriteria criteria);

    boolean updateActive(Transaction transaction, Instant expectedUpdatedAt);

    boolean softDelete(UUID id, UUID userId, Instant deletedAt);
}
