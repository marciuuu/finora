package com.finora.domain.auth;

import java.time.Instant;
import java.util.UUID;
import java.util.regex.Pattern;

public record RefreshToken(
        UUID id,
        UUID userId,
        UUID familyId,
        String tokenHash,
        Instant expiresAt,
        Instant revokedAt,
        UUID replacedByTokenId,
        Instant createdAt,
        Instant updatedAt
) {

    private static final Pattern SHA256_HEX_PATTERN = Pattern.compile("^[a-f0-9]{64}$");

    public RefreshToken {
        if (id == null || userId == null || familyId == null) {
            throw new IllegalArgumentException("RefreshToken identifiers must not be null.");
        }
        if (tokenHash == null || !SHA256_HEX_PATTERN.matcher(tokenHash).matches()) {
            throw new IllegalArgumentException("RefreshToken hash must be a 64-character lowercase SHA-256 hex digest.");
        }
        if (expiresAt == null || createdAt == null || updatedAt == null) {
            throw new IllegalArgumentException("RefreshToken timestamps must not be null.");
        }
        if (!expiresAt.isAfter(createdAt)) {
            throw new IllegalArgumentException("RefreshToken expiration must be after creation.");
        }
        if (replacedByTokenId != null && revokedAt == null) {
            throw new IllegalArgumentException("Replaced refresh token must have a revokedAt timestamp.");
        }
        if (id.equals(replacedByTokenId)) {
            throw new IllegalArgumentException("RefreshToken cannot replace itself.");
        }
    }

    public boolean isRevoked() {
        return revokedAt != null;
    }

    public boolean isExpired(Instant referenceTime) {
        if (referenceTime == null) {
            throw new IllegalArgumentException("Reference time must not be null.");
        }
        return !referenceTime.isBefore(expiresAt);
    }

    public boolean isActive(Instant referenceTime) {
        return !isRevoked() && !isExpired(referenceTime);
    }

    public RefreshToken revoke(Instant revocationTime) {
        if (revocationTime == null) {
            throw new IllegalArgumentException("Revocation time must not be null.");
        }
        if (isRevoked()) {
            throw new RefreshTokenAlreadyRevokedException(familyId);
        }
        return new RefreshToken(
                id,
                userId,
                familyId,
                tokenHash,
                expiresAt,
                revocationTime,
                null,
                createdAt,
                revocationTime
        );
    }

    public RefreshToken rotateTo(UUID replacementTokenId, Instant rotationTime) {
        if (replacementTokenId == null || rotationTime == null) {
            throw new IllegalArgumentException("Replacement token id and rotation time must not be null.");
        }
        if (id.equals(replacementTokenId)) {
            throw new IllegalArgumentException("RefreshToken cannot be rotated to itself.");
        }
        if (isRevoked()) {
            throw new RefreshTokenAlreadyRevokedException(familyId);
        }
        return new RefreshToken(
                id,
                userId,
                familyId,
                tokenHash,
                expiresAt,
                rotationTime,
                replacementTokenId,
                createdAt,
                rotationTime
        );
    }

    @Override
    public String toString() {
        return "RefreshToken[id=" + id
                + ", userId=" + userId
                + ", familyId=" + familyId
                + ", tokenHash=[REDACTED]"
                + ", expiresAt=" + expiresAt
                + ", revokedAt=" + revokedAt
                + ", replacedByTokenId=" + replacedByTokenId
                + ", createdAt=" + createdAt
                + ", updatedAt=" + updatedAt + "]";
    }
}
