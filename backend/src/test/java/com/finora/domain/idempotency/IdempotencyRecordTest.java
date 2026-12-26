package com.finora.domain.idempotency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class IdempotencyRecordTest {

    private static final String VALID_HASH = "a".repeat(64);
    private static final String OTHER_HASH = "b".repeat(64);

    @Test
    void startsInProgressWithShortTtlAndExtendsExpirationTo24HoursOnCompletion() {
        UUID id = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        IdempotencyKey key = IdempotencyKey.of(UUID.randomUUID());
        Instant now = Instant.parse("2026-04-12T15:00:00Z");

        IdempotencyRecord started = IdempotencyRecord.start(
                new IdempotencyReservation(id, userId, key, VALID_HASH),
                now,
                Duration.ofSeconds(60)
        );

        assertThat(started.status()).isEqualTo(IdempotencyStatus.IN_PROGRESS);
        assertThat(started.responseStatus()).isNull();
        assertThat(started.responseBody()).isNull();
        assertThat(started.expiresAt()).isEqualTo(Instant.parse("2026-04-12T15:01:00Z"));
        assertThat(started.isExpired(now.plusSeconds(59))).isFalse();
        assertThat(started.isExpired(now.plusSeconds(60))).isTrue();
        assertThat(started.matchesRequestHash(VALID_HASH)).isTrue();
        assertThat(started.matchesRequestHash(OTHER_HASH)).isFalse();

        Instant completedAt = now.plusSeconds(2);
        IdempotencyRecord completed = started.complete(
                new IdempotencyCompletion(201, "{\"id\":\"123\"}"),
                completedAt,
                Duration.ofHours(24)
        );

        assertThat(completed.status()).isEqualTo(IdempotencyStatus.COMPLETED);
        assertThat(completed.responseStatus()).isEqualTo(201);
        assertThat(completed.responseBody()).isEqualTo("{\"id\":\"123\"}");
        assertThat(completed.expiresAt()).isEqualTo(completedAt.plus(Duration.ofHours(24)));
        assertThat(completed.updatedAt()).isEqualTo(completedAt);
    }

    @Test
    void enforcesStatusInvariantsAndHashFormat() {
        Instant now = Instant.parse("2026-04-12T15:00:00Z");
        Instant expires = now.plus(Duration.ofHours(24));

        assertThatThrownBy(() -> new IdempotencyRecord(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                "short-hash",
                IdempotencyStatus.IN_PROGRESS,
                null,
                null,
                expires,
                now,
                now
        )).isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> new IdempotencyRecord(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                VALID_HASH,
                IdempotencyStatus.COMPLETED,
                null,
                "{\"ok\":true}",
                expires,
                now,
                now
        )).isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> new IdempotencyRecord(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                VALID_HASH,
                IdempotencyStatus.IN_PROGRESS,
                201,
                "{\"ok\":true}",
                expires,
                now,
                now
        )).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsInvalidTransitionsTtlsNullTimestampsAndValidatesHashNormalization() {
        UUID id = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        IdempotencyKey key = IdempotencyKey.of(UUID.randomUUID());
        Instant now = Instant.parse("2026-04-12T15:00:00Z");
        IdempotencyReservation reservation = new IdempotencyReservation(id, userId, key, VALID_HASH);

        assertThatThrownBy(() -> IdempotencyRecord.start(null, now, Duration.ofSeconds(60)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> IdempotencyRecord.start(reservation, null, Duration.ofSeconds(60)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> IdempotencyRecord.start(reservation, now, Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> IdempotencyRecord.start(reservation, now, Duration.ofSeconds(-1)))
                .isInstanceOf(IllegalArgumentException.class);

        IdempotencyRecord started = IdempotencyRecord.start(reservation, now, Duration.ofSeconds(60));
        assertThat(started.matchesRequestHash(null)).isFalse();
        assertThat(started.matchesRequestHash("  " + VALID_HASH.toUpperCase() + "  ")).isTrue();
        assertThatThrownBy(() -> started.isExpired(null)).isInstanceOf(IllegalArgumentException.class);

        IdempotencyCompletion completion = new IdempotencyCompletion(201, "{\"id\":\"1\"}");
        assertThatThrownBy(() -> started.complete(null, now, Duration.ofHours(24)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> started.complete(completion, null, Duration.ofHours(24)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> started.complete(completion, now, Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class);

        IdempotencyRecord completed = started.complete(completion, now.plusSeconds(1), Duration.ofHours(24));
        assertThatThrownBy(() -> completed.complete(completion, now.plusSeconds(2), Duration.ofHours(24)))
                .isInstanceOf(IllegalStateException.class);

        assertThatThrownBy(() -> new IdempotencyReservation(null, userId, key, VALID_HASH))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new IdempotencyReservation(id, null, key, VALID_HASH))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new IdempotencyReservation(id, userId, null, VALID_HASH))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new IdempotencyReservation(id, userId, key, "   "))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new IdempotencyCompletion(201, "   "))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
