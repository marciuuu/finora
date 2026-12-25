package com.finora.application.auth;

import com.finora.domain.auth.RefreshToken;
import com.finora.domain.auth.RefreshTokenRepository;
import java.time.Clock;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LogoutUseCase {

    private final RefreshTokenRepository refreshTokenRepository;
    private final OpaqueTokenService opaqueTokenService;
    private final Clock clock;

    @Autowired
    public LogoutUseCase(
            RefreshTokenRepository refreshTokenRepository,
            OpaqueTokenService opaqueTokenService
    ) {
        this(refreshTokenRepository, opaqueTokenService, Clock.systemUTC());
    }

    LogoutUseCase(
            RefreshTokenRepository refreshTokenRepository,
            OpaqueTokenService opaqueTokenService,
            Clock clock
    ) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.opaqueTokenService = opaqueTokenService;
        this.clock = clock;
    }

    @Transactional
    public void execute(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        String tokenHash = opaqueTokenService.hash(rawRefreshToken);
        Optional<RefreshToken> existing = refreshTokenRepository.findByTokenHash(tokenHash);
        if (existing.isEmpty() || existing.get().isRevoked()) {
            return;
        }
        refreshTokenRepository.markRevoked(existing.get().id(), clock.instant(), null);
    }
}
