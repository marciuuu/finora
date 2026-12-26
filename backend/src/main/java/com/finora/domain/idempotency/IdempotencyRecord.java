package com.finora.domain.idempotency;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

public record IdempotencyRecord(
        UUID id,
        UUID userId,
        UUID idempotencyKey,
        String requestHash,
        IdempotencyStatus status,
        Integer responseStatus,
        String responseBody,
        Instant expiresAt,
        Instant createdAt,
        Instant updatedAt
) {

    private static final Pattern SHA256_HEX_PATTERN = Pattern.compile("^[0-9a-f]{64}$");

    public IdempotencyRecord {
        if (id == null || userId == null || idempotencyKey == null) {
            throw new IllegalArgumentException("Idempotency identifiers must not be null.");
        }
        if (requestHash == null || !SHA256_HEX_PATTERN.matcher(requestHash.trim().toLowerCase(Locale.ROOT)).matches()) {
            throw new IllegalArgumentException("Request hash must be a valid 64-char hex SHA-256.");
        }
        requestHash = requestHash.trim().toLowerCase(Locale.ROOT);
        if (status == null) {
            throw new IllegalArgumentException("Idempotency status must not be null.");
        }
        if (expiresAt == null || createdAt == null || updatedAt == null) {
            throw new IllegalArgumentException("Idempotency timestamps must not be null.");
        }
        validateStatusPayload(status, responseStatus, responseBody);
    }

    public static IdempotencyRecord start(IdempotencyReservation reservation, Instant now, Duration ttl) {
        if (reservation == null || now == null || ttl == null || ttl.isNegative() || ttl.isZero()) {
            throw new IllegalArgumentException("Reservation, timestamp, and positive TTL are required.");
        }
        return new IdempotencyRecord(
                reservation.id(),
                reservation.userId(),
                reservation.key().value(),
                reservation.requestHash(),
                IdempotencyStatus.IN_PROGRESS,
                null,
                null,
                now.plus(ttl),
                now,
                now
        );
    }

    public IdempotencyRecord complete(
            IdempotencyCompletion completion,
            Instant completedAt,
            Duration completedTtl
    ) {
        if (status != IdempotencyStatus.IN_PROGRESS) {
            throw new IllegalStateException("Only IN_PROGRESS idempotency records can be completed.");
        }
        if (completion == null || completedAt == null || completedTtl == null
                || completedTtl.isNegative() || completedTtl.isZero()) {
            throw new IllegalArgumentException("Completion payload, timestamp, and positive TTL are required.");
        }
        return new IdempotencyRecord(
                id,
                userId,
                idempotencyKey,
                requestHash,
                IdempotencyStatus.COMPLETED,
                completion.statusCode(),
                completion.bodyJson(),
                completedAt.plus(completedTtl),
                createdAt,
                completedAt
        );
    }

    public boolean isExpired(Instant now) {
        if (now == null) {
            throw new IllegalArgumentException("Current timestamp must not be null.");
        }
        return !expiresAt.isAfter(now);
    }

    public boolean matchesRequestHash(String candidateHash) {
        if (candidateHash == null) {
            return false;
        }
        byte[] expected = requestHash.getBytes(StandardCharsets.UTF_8);
        byte[] actual = candidateHash.trim().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected, actual);
    }

    private static void validateStatusPayload(
            IdempotencyStatus status,
            Integer responseStatus,
            String responseBody
    ) {
        if (status == IdempotencyStatus.IN_PROGRESS) {
            if (responseStatus != null || responseBody != null) {
                throw new IllegalArgumentException("IN_PROGRESS record must not have response payload.");
            }
            return;
        }
        if (responseStatus == null || responseBody == null || responseBody.isBlank()) {
            throw new IllegalArgumentException("COMPLETED record must include response status and body.");
        }
    }
}
