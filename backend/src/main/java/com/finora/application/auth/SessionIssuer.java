package com.finora.application.auth;

import com.finora.domain.auth.RefreshToken;
import com.finora.domain.auth.RefreshTokenRepository;
import com.finora.domain.auth.User;
import java.time.Instant;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class SessionIssuer {

    private final RefreshTokenRepository refreshTokenRepository;
    private final AccessTokenIssuer accessTokenIssuer;
    private final OpaqueTokenService opaqueTokenService;
    private final long refreshTokenTtlSeconds;

    public SessionIssuer(
            RefreshTokenRepository refreshTokenRepository,
            AccessTokenIssuer accessTokenIssuer,
            OpaqueTokenService opaqueTokenService,
            @Value("${finora.security.refresh-token.ttl-seconds:604800}") long refreshTokenTtlSeconds
    ) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.accessTokenIssuer = accessTokenIssuer;
        this.opaqueTokenService = opaqueTokenService;
        this.refreshTokenTtlSeconds = refreshTokenTtlSeconds;
    }

    public AuthSessionResult issueNewFamily(User user, Instant now) {
        return issueForFamily(user, UUID.randomUUID(), now);
    }

    public AuthSessionResult issueForFamily(User user, UUID familyId, Instant now) {
        String rawRefreshToken = opaqueTokenService.generateRawToken();
        RefreshToken refreshToken = buildRefreshToken(user.id(), familyId, rawRefreshToken, now);
        refreshTokenRepository.save(refreshToken);
        return buildSessionResult(user, rawRefreshToken);
    }

    public RefreshToken createReplacementToken(User user, UUID familyId, String rawRefreshToken, Instant now) {
        RefreshToken replacement = buildRefreshToken(user.id(), familyId, rawRefreshToken, now);
        return refreshTokenRepository.save(replacement);
    }

    public AuthSessionResult buildSessionResult(User user, String rawRefreshToken) {
        String accessToken = accessTokenIssuer.generateAccessToken(user);
        return new AuthSessionResult(accessToken, accessTokenIssuer.accessTokenTtlSeconds(), rawRefreshToken, user);
    }

    private RefreshToken buildRefreshToken(UUID userId, UUID familyId, String rawRefreshToken, Instant now) {
        return new RefreshToken(
                UUID.randomUUID(),
                userId,
                familyId,
                opaqueTokenService.hash(rawRefreshToken),
                now.plusSeconds(refreshTokenTtlSeconds),
                null,
                null,
                now,
                now
        );
    }
}
