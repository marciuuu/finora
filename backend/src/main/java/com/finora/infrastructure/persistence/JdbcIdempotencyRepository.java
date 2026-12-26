package com.finora.infrastructure.persistence;

import com.finora.domain.idempotency.IdempotencyRecord;
import com.finora.domain.idempotency.IdempotencyRepository;
import com.finora.domain.idempotency.IdempotencyStatus;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcIdempotencyRepository implements IdempotencyRepository {

    private final JdbcClient jdbcClient;

    public JdbcIdempotencyRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public boolean tryReserve(IdempotencyRecord record, Instant now) {
        jdbcClient.sql("""
                        DELETE FROM idempotency_keys
                        WHERE user_id = :userId
                          AND idempotency_key = :idempotencyKey
                          AND expires_at <= :now
                        """)
                .param("userId", record.userId())
                .param("idempotencyKey", record.idempotencyKey())
                .param("now", toOffsetDateTime(now))
                .update();

        int inserted = jdbcClient.sql("""
                        INSERT INTO idempotency_keys (
                            id, user_id, idempotency_key, request_hash, status,
                            response_status, response_body, expires_at, created_at, updated_at
                        ) VALUES (
                            :id, :userId, :idempotencyKey, :requestHash, :status,
                            NULL, NULL, :expiresAt, :createdAt, :updatedAt
                        )
                        ON CONFLICT (user_id, idempotency_key) DO NOTHING
                        """)
                .param("id", record.id())
                .param("userId", record.userId())
                .param("idempotencyKey", record.idempotencyKey())
                .param("requestHash", record.requestHash())
                .param("status", record.status().name())
                .param("expiresAt", toOffsetDateTime(record.expiresAt()))
                .param("createdAt", toOffsetDateTime(record.createdAt()))
                .param("updatedAt", toOffsetDateTime(record.updatedAt()))
                .update();
        return inserted == 1;
    }

    @Override
    public Optional<IdempotencyRecord> findByUserIdAndKey(UUID userId, UUID idempotencyKey) {
        return jdbcClient.sql("""
                        SELECT id, user_id, idempotency_key, request_hash, status,
                               response_status, response_body::text AS response_body,
                               expires_at, created_at, updated_at
                        FROM idempotency_keys
                        WHERE user_id = :userId AND idempotency_key = :idempotencyKey
                        """)
                .param("userId", userId)
                .param("idempotencyKey", idempotencyKey)
                .query(this::mapRecord)
                .optional();
    }

    @Override
    public boolean markCompleted(UUID reservationId, IdempotencyRecord completedRecord) {
        if (reservationId == null || completedRecord == null) {
            return false;
        }
        int updated = jdbcClient.sql("""
                        UPDATE idempotency_keys
                        SET status = :status,
                            response_status = :responseStatus,
                            response_body = CAST(:responseBody AS jsonb),
                            expires_at = :expiresAt,
                            updated_at = :updatedAt
                        WHERE id = :reservationId
                          AND user_id = :userId
                          AND idempotency_key = :idempotencyKey
                          AND status = 'IN_PROGRESS'
                        """)
                .param("status", completedRecord.status().name())
                .param("responseStatus", completedRecord.responseStatus())
                .param("responseBody", completedRecord.responseBody())
                .param("expiresAt", toOffsetDateTime(completedRecord.expiresAt()))
                .param("updatedAt", toOffsetDateTime(completedRecord.updatedAt()))
                .param("reservationId", reservationId)
                .param("userId", completedRecord.userId())
                .param("idempotencyKey", completedRecord.idempotencyKey())
                .update();
        return updated == 1;
    }

    @Override
    public void releaseInProgress(UUID reservationId, UUID userId, UUID idempotencyKey) {
        if (reservationId == null || userId == null || idempotencyKey == null) {
            return;
        }
        jdbcClient.sql("""
                        DELETE FROM idempotency_keys
                        WHERE id = :id
                          AND user_id = :userId
                          AND idempotency_key = :idempotencyKey
                          AND status = 'IN_PROGRESS'
                        """)
                .param("id", reservationId)
                .param("userId", userId)
                .param("idempotencyKey", idempotencyKey)
                .update();
    }

    private IdempotencyRecord mapRecord(ResultSet rs, int rowNum) throws SQLException {
        Integer responseStatus = rs.getObject("response_status") != null
                ? rs.getInt("response_status")
                : null;
        return new IdempotencyRecord(
                rs.getObject("id", UUID.class),
                rs.getObject("user_id", UUID.class),
                rs.getObject("idempotency_key", UUID.class),
                rs.getString("request_hash").trim(),
                IdempotencyStatus.valueOf(rs.getString("status")),
                responseStatus,
                rs.getString("response_body"),
                rs.getObject("expires_at", OffsetDateTime.class).toInstant(),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                rs.getObject("updated_at", OffsetDateTime.class).toInstant()
        );
    }

    private static OffsetDateTime toOffsetDateTime(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}
