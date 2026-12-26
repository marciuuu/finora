package com.finora.domain.idempotency;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface IdempotencyRepository {

    boolean tryReserve(IdempotencyRecord record, Instant now);

    Optional<IdempotencyRecord> findByUserIdAndKey(UUID userId, UUID idempotencyKey);

    boolean markCompleted(UUID reservationId, IdempotencyRecord completedRecord);

    void releaseInProgress(UUID reservationId, UUID userId, UUID idempotencyKey);
}
