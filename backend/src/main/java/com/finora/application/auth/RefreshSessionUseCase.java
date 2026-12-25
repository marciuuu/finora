package com.finora.application.auth;

import com.finora.domain.auth.RefreshToken;
import com.finora.domain.auth.RefreshTokenRepository;
import com.finora.domain.auth.User;
import com.finora.domain.auth.UserRepository;
import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RefreshSessionUseCase {

    private static final Logger LOGGER = LoggerFactory.getLogger(RefreshSessionUseCase.class);

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final OpaqueTokenService opaqueTokenService;
    private final SessionIssuer sessionIssuer;
    private final Clock clock;

    @Autowired
    public RefreshSessionUseCase(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            OpaqueTokenService opaqueTokenService,
            SessionIssuer sessionIssuer
    ) {
        this(userRepository, refreshTokenRepository, opaqueTokenService, sessionIssuer, Clock.systemUTC());
    }

    RefreshSessionUseCase(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            OpaqueTokenService opaqueTokenService,
            SessionIssuer sessionIssuer,
            Clock clock
    ) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.opaqueTokenService = opaqueTokenService;
        this.sessionIssuer = sessionIssuer;
        this.clock = clock;
    }

    @Transactional(noRollbackFor = InvalidRefreshTokenException.class)
    public AuthSessionResult execute(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new InvalidRefreshTokenException();
        }
        Instant now = clock.instant();
        String tokenHash = opaqueTokenService.hash(rawRefreshToken);
        RefreshToken existing = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(InvalidRefreshTokenException::new);

        if (existing.isRevoked()) {
            revokeFamilyOnReuse(existing, now);
            throw new InvalidRefreshTokenException();
        }
        if (existing.isExpired(now)) {
            throw new InvalidRefreshTokenException();
        }

        User user = userRepository.findById(existing.userId())
                .orElseThrow(InvalidRefreshTokenException::new);
        return rotateToken(existing, user, now);
    }

    private AuthSessionResult rotateToken(RefreshToken existing, User user, Instant now) {
        String newRawRefreshToken = opaqueTokenService.generateRawToken();
        RefreshToken replacement = sessionIssuer.createReplacementToken(
                user, existing.familyId(), newRawRefreshToken, now
        );

        boolean revoked = refreshTokenRepository.markRevoked(existing.id(), now, replacement.id());
        if (!revoked) {
            revokeFamilyOnReuse(existing, now);
            throw new InvalidRefreshTokenException();
        }
        return sessionIssuer.buildSessionResult(user, newRawRefreshToken);
    }

    private void revokeFamilyOnReuse(RefreshToken compromisedToken, Instant now) {
        int revokedCount = refreshTokenRepository.revokeFamily(compromisedToken.familyId(), now);
        LOGGER.warn(
                "Refresh token reuse detected; revoked token family familyId={} userId={} revokedCount={}",
                compromisedToken.familyId(),
                compromisedToken.userId(),
                revokedCount
        );
    }
}
