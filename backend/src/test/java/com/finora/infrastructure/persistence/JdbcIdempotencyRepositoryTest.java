package com.finora.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.finora.domain.idempotency.IdempotencyCompletion;
import com.finora.domain.idempotency.IdempotencyKey;
import com.finora.domain.idempotency.IdempotencyRecord;
import com.finora.domain.idempotency.IdempotencyReservation;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.simple.JdbcClient;

class JdbcIdempotencyRepositoryTest {

    @Test
    void releaseInProgressFiltersByExactReservationIdUserIdAndKey() {
        JdbcClient jdbcClient = mock(JdbcClient.class);
        JdbcClient.StatementSpec statementSpec = mock(JdbcClient.StatementSpec.class);

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        when(jdbcClient.sql(sqlCaptor.capture())).thenReturn(statementSpec);
        when(statementSpec.param(anyString(), any())).thenReturn(statementSpec);
        when(statementSpec.update()).thenReturn(1);

        UUID reservationId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID idempotencyKey = UUID.randomUUID();

        JdbcIdempotencyRepository repository = new JdbcIdempotencyRepository(jdbcClient);
        repository.releaseInProgress(reservationId, userId, idempotencyKey);

        assertThat(sqlCaptor.getValue())
                .contains("WHERE id = :id")
                .contains("AND user_id = :userId")
                .contains("AND idempotency_key = :idempotencyKey")
                .contains("AND status = 'IN_PROGRESS'");
        verify(statementSpec).param("id", reservationId);
        verify(statementSpec).param("userId", userId);
        verify(statementSpec).param("idempotencyKey", idempotencyKey);
    }

    @Test
    void releaseInProgressSkipsQueryWhenAnyIdentifierIsNull() {
        JdbcClient jdbcClient = mock(JdbcClient.class);
        JdbcIdempotencyRepository repository = new JdbcIdempotencyRepository(jdbcClient);

        repository.releaseInProgress(null, UUID.randomUUID(), UUID.randomUUID());
        repository.releaseInProgress(UUID.randomUUID(), null, UUID.randomUUID());
        repository.releaseInProgress(UUID.randomUUID(), UUID.randomUUID(), null);

        verifyNoInteractions(jdbcClient);
    }

    @Test
    void markCompletedUpdatesExpiresAtUsingReservationIdFencingTokenAndReturnsFalseWhenZeroRowsUpdated() {
        JdbcClient jdbcClient = mock(JdbcClient.class);
        JdbcClient.StatementSpec statementSpec = mock(JdbcClient.StatementSpec.class);

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        when(jdbcClient.sql(sqlCaptor.capture())).thenReturn(statementSpec);
        when(statementSpec.param(anyString(), any())).thenReturn(statementSpec);
        when(statementSpec.update()).thenReturn(1).thenReturn(0);

        Instant now = Instant.parse("2026-04-12T15:00:00Z");
        Instant completedAt = now.plusSeconds(3);
        UUID reservationId = UUID.randomUUID();
        IdempotencyRecord started = IdempotencyRecord.start(
                new IdempotencyReservation(reservationId, UUID.randomUUID(), IdempotencyKey.of(UUID.randomUUID()), "a".repeat(64)),
                now,
                Duration.ofSeconds(60)
        );
        IdempotencyRecord completed = started.complete(
                new IdempotencyCompletion(201, "{\"id\":\"tx-1\"}"),
                completedAt,
                Duration.ofHours(24)
        );

        JdbcIdempotencyRepository repository = new JdbcIdempotencyRepository(jdbcClient);
        UUID staleReservationId = UUID.randomUUID();
        boolean marked = repository.markCompleted(reservationId, completed);
        boolean staleMarked = repository.markCompleted(staleReservationId, completed);

        assertThat(marked).isTrue();
        assertThat(staleMarked).isFalse();
        assertThat(sqlCaptor.getValue())
                .contains("expires_at = :expiresAt")
                .contains("WHERE id = :reservationId")
                .contains("AND user_id = :userId")
                .contains("AND idempotency_key = :idempotencyKey")
                .contains("AND status = 'IN_PROGRESS'");
        verify(statementSpec).param("reservationId", reservationId);
        verify(statementSpec).param("reservationId", staleReservationId);
        verify(statementSpec, times(2)).param("idempotencyKey", completed.idempotencyKey());
        verify(statementSpec, times(2)).param("expiresAt", OffsetDateTime.ofInstant(completedAt.plus(Duration.ofHours(24)), ZoneOffset.UTC));
    }

    @Test
    void markCompletedReturnsFalseWithoutQueryingWhenArgumentsAreNull() {
        JdbcClient jdbcClient = mock(JdbcClient.class);
        JdbcIdempotencyRepository repository = new JdbcIdempotencyRepository(jdbcClient);

        Instant now = Instant.parse("2026-04-12T15:00:00Z");
        IdempotencyRecord completed = IdempotencyRecord.start(
                new IdempotencyReservation(UUID.randomUUID(), UUID.randomUUID(), IdempotencyKey.of(UUID.randomUUID()), "a".repeat(64)),
                now,
                Duration.ofSeconds(60)
        ).complete(new IdempotencyCompletion(201, "{\"id\":\"tx-1\"}"), now.plusSeconds(1), Duration.ofHours(24));

        assertThat(repository.markCompleted(null, completed)).isFalse();
        assertThat(repository.markCompleted(UUID.randomUUID(), null)).isFalse();
        verifyNoInteractions(jdbcClient);
    }
}
