package com.finora.domain.idempotency;

import java.util.UUID;

public record IdempotencyReservation(
        UUID id,
        UUID userId,
        IdempotencyKey key,
        String requestHash
) {

    public IdempotencyReservation {
        if (id == null) {
            throw new IllegalArgumentException("Idempotency record id must not be null.");
        }
        if (userId == null) {
            throw new IllegalArgumentException("Idempotency userId must not be null.");
        }
        if (key == null) {
            throw new IllegalArgumentException("Idempotency key must not be null.");
        }
        if (requestHash == null || requestHash.isBlank()) {
            throw new IllegalArgumentException("Request hash must not be blank.");
        }
    }
}
