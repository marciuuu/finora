package com.finora.domain.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class RefreshTokenTest {

    private static final Instant CREATED_AT = Instant.parse("2026-04-12T15:00:00Z");
    private static final Instant EXPIRES_AT = CREATED_AT.plusSeconds(604_800);
    private static final String VALID_SHA256 = "a".repeat(64);

    @Test
    void activeTokenReportsActiveUntilExpiration() {
        RefreshToken token = activeToken();

        assertThat(token.isRevoked()).isFalse();
        assertThat(token.isExpired(CREATED_AT.plusSeconds(10))).isFalse();
        assertThat(token.isActive(CREATED_AT.plusSeconds(10))).isTrue();
        assertThat(token.isExpired(EXPIRES_AT)).isTrue();
        assertThat(token.isActive(EXPIRES_AT)).isFalse();
    }

    @Test
    void revokeMarksTokenRevokedAndPreventsReuse() {
        RefreshToken token = activeToken();
        Instant revokeTime = CREATED_AT.plusSeconds(60);

        RefreshToken revoked = token.revoke(revokeTime);

        assertThat(revoked.isRevoked()).isTrue();
        assertThat(revoked.isActive(revokeTime)).isFalse();
        assertThat(revoked.revokedAt()).isEqualTo(revokeTime);
        assertThat(revoked.replacedByTokenId()).isNull();

        assertThatThrownBy(() -> revoked.revoke(revokeTime.plusSeconds(5)))
                .isInstanceOf(RefreshTokenAlreadyRevokedException.class)
                .satisfies(ex -> assertThat(((RefreshTokenAlreadyRevokedException) ex).familyId())
                        .isEqualTo(token.familyId()));
    }

    @Test
    void rotateToRevokesTokenAndLinksReplacement() {
        RefreshToken token = activeToken();
        UUID replacementId = UUID.randomUUID();
        Instant rotationTime = CREATED_AT.plusSeconds(120);

        RefreshToken rotated = token.rotateTo(replacementId, rotationTime);

        assertThat(rotated.isRevoked()).isTrue();
        assertThat(rotated.revokedAt()).isEqualTo(rotationTime);
        assertThat(rotated.replacedByTokenId()).isEqualTo(replacementId);

        assertThatThrownBy(() -> rotated.rotateTo(UUID.randomUUID(), rotationTime.plusSeconds(10)))
                .isInstanceOf(RefreshTokenAlreadyRevokedException.class)
                .satisfies(ex -> assertThat(((RefreshTokenAlreadyRevokedException) ex).familyId())
                        .isEqualTo(token.familyId()));
    }

    @Test
    void rejectsSelfReplacementOrReplacedWithoutRevokedAt() {
        RefreshToken token = activeToken();

        assertThatThrownBy(() -> token.rotateTo(token.id(), CREATED_AT.plusSeconds(10)))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> new RefreshToken(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                VALID_SHA256,
                EXPIRES_AT,
                null,
                UUID.randomUUID(),
                CREATED_AT,
                CREATED_AT))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
        "short",
        "gggggggggggggggggggggggggggggggggggggggggggggggggggggggggggggggg",
        "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"
    })
    void rejectsInvalidSha256TokenHash(String invalidHash) {
        assertThatThrownBy(() -> new RefreshToken(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                invalidHash,
                EXPIRES_AT,
                null,
                null,
                CREATED_AT,
                CREATED_AT))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsExpirationNotAfterCreationAndNullReferenceTime() {
        assertThatThrownBy(() -> new RefreshToken(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                VALID_SHA256,
                CREATED_AT,
                null,
                null,
                CREATED_AT,
                CREATED_AT))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> new RefreshToken(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                VALID_SHA256,
                CREATED_AT.minusSeconds(1),
                null,
                null,
                CREATED_AT,
                CREATED_AT))
                .isInstanceOf(IllegalArgumentException.class);

        RefreshToken token = activeToken();
        assertThatThrownBy(() -> token.isExpired(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void toStringRedactsTokenHash() {
        RefreshToken token = activeToken();

        String rendered = token.toString();

        assertThat(rendered).contains("[REDACTED]");
        assertThat(rendered).doesNotContain(VALID_SHA256);
    }

    private RefreshToken activeToken() {
        return new RefreshToken(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                VALID_SHA256,
                EXPIRES_AT,
                null,
                null,
                CREATED_AT,
                CREATED_AT);
    }
}
