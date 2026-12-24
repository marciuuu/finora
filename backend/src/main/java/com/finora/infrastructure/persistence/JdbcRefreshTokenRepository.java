package com.finora.infrastructure.persistence;

import com.finora.domain.auth.RefreshToken;
import com.finora.domain.auth.RefreshTokenRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcRefreshTokenRepository implements RefreshTokenRepository {

    private final JdbcClient jdbcClient;

    public JdbcRefreshTokenRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public RefreshToken save(RefreshToken refreshToken) {
        jdbcClient.sql("""
                        INSERT INTO refresh_tokens (
                            id, user_id, family_id, token_hash, expires_at,
                            revoked_at, replaced_by_token_id, created_at, updated_at
                        )
                        VALUES (
                            :id, :userId, :familyId, :tokenHash, :expiresAt,
                            :revokedAt, :replacedByTokenId, :createdAt, :updatedAt
                        )
                        """)
                .param("id", refreshToken.id())
                .param("userId", refreshToken.userId())
                .param("familyId", refreshToken.familyId())
                .param("tokenHash", refreshToken.tokenHash())
                .param("expiresAt", toUtcOffsetDateTime(refreshToken.expiresAt()))
                .param("revokedAt", toNullableUtcOffsetDateTime(refreshToken.revokedAt()), Types.TIMESTAMP_WITH_TIMEZONE)
                .param("replacedByTokenId", refreshToken.replacedByTokenId(), Types.OTHER)
                .param("createdAt", toUtcOffsetDateTime(refreshToken.createdAt()))
                .param("updatedAt", toUtcOffsetDateTime(refreshToken.updatedAt()))
                .update();
        return refreshToken;
    }

    @Override
    public Optional<RefreshToken> findByTokenHash(String tokenHash) {
        return jdbcClient.sql("""
                        SELECT id, user_id, family_id, token_hash, expires_at,
                               revoked_at, replaced_by_token_id, created_at, updated_at
                        FROM refresh_tokens
                        WHERE token_hash = :tokenHash
                        """)
                .param("tokenHash", tokenHash)
                .query(this::mapRefreshToken)
                .optional();
    }

    @Override
    public boolean markRevoked(UUID tokenId, Instant revokedAt, UUID replacedByTokenId) {
        OffsetDateTime revokedTimestamp = toUtcOffsetDateTime(revokedAt);
        int rowsAffected = jdbcClient.sql("""
                        UPDATE refresh_tokens
                        SET revoked_at = :revokedAt,
                            replaced_by_token_id = :replacedByTokenId,
                            updated_at = :updatedAt
                        WHERE id = :id
                          AND revoked_at IS NULL
                        """)
                .param("id", tokenId)
                .param("revokedAt", revokedTimestamp)
                .param("replacedByTokenId", replacedByTokenId, Types.OTHER)
                .param("updatedAt", revokedTimestamp)
                .update();
        return rowsAffected == 1;
    }

    @Override
    public int revokeFamily(UUID familyId, Instant revokedAt) {
        OffsetDateTime revokedTimestamp = toUtcOffsetDateTime(revokedAt);
        return jdbcClient.sql("""
                        UPDATE refresh_tokens
                        SET revoked_at = :revokedAt,
                            updated_at = :updatedAt
                        WHERE family_id = :familyId
                          AND revoked_at IS NULL
                        """)
                .param("familyId", familyId)
                .param("revokedAt", revokedTimestamp)
                .param("updatedAt", revokedTimestamp)
                .update();
    }

    private RefreshToken mapRefreshToken(ResultSet rs, int rowNum) throws SQLException {
        OffsetDateTime revokedAt = rs.getObject("revoked_at", OffsetDateTime.class);
        return new RefreshToken(
                rs.getObject("id", UUID.class),
                rs.getObject("user_id", UUID.class),
                rs.getObject("family_id", UUID.class),
                rs.getString("token_hash"),
                rs.getObject("expires_at", OffsetDateTime.class).toInstant(),
                revokedAt != null ? revokedAt.toInstant() : null,
                rs.getObject("replaced_by_token_id", UUID.class),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                rs.getObject("updated_at", OffsetDateTime.class).toInstant()
        );
    }

    private OffsetDateTime toUtcOffsetDateTime(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private OffsetDateTime toNullableUtcOffsetDateTime(Instant instant) {
        return instant != null ? OffsetDateTime.ofInstant(instant, ZoneOffset.UTC) : null;
    }
}
