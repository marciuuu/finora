package com.finora.domain.auth;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface RefreshTokenRepository {

    RefreshToken save(RefreshToken refreshToken);

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    boolean markRevoked(UUID tokenId, Instant revokedAt, UUID replacedByTokenId);

    int revokeFamily(UUID familyId, Instant revokedAt);
}
