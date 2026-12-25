package com.finora.application.auth;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.finora.domain.auth.RefreshToken;
import com.finora.domain.auth.RefreshTokenRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LogoutUseCaseTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-04-15T12:00:00Z");

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    private OpaqueTokenService opaqueTokenService;
    private LogoutUseCase useCase;

    @BeforeEach
    void setUp() {
        opaqueTokenService = new OpaqueTokenService();
        Clock fixedClock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
        useCase = new LogoutUseCase(refreshTokenRepository, opaqueTokenService, fixedClock);
    }

    @Test
    void revokesActiveRefreshTokenOnLogout() {
        String rawToken = opaqueTokenService.generateRawToken();
        String tokenHash = opaqueTokenService.hash(rawToken);
        RefreshToken activeToken = new RefreshToken(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                tokenHash,
                FIXED_NOW.plusSeconds(3600),
                null,
                null,
                FIXED_NOW.minusSeconds(60),
                FIXED_NOW.minusSeconds(60)
        );
        when(refreshTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.of(activeToken));

        useCase.execute(rawToken);

        verify(refreshTokenRepository).markRevoked(activeToken.id(), FIXED_NOW, null);
    }

    @Test
    void ignoresBlankOrUnknownTokensIdempotently() {
        useCase.execute(null);
        useCase.execute("   ");

        String unknownRaw = opaqueTokenService.generateRawToken();
        when(refreshTokenRepository.findByTokenHash(opaqueTokenService.hash(unknownRaw)))
                .thenReturn(Optional.empty());
        useCase.execute(unknownRaw);

        verify(refreshTokenRepository, never()).markRevoked(any(), any(), any());
    }

    @Test
    void ignoresAlreadyRevokedRefreshTokenIdempotently() {
        String rawToken = opaqueTokenService.generateRawToken();
        String tokenHash = opaqueTokenService.hash(rawToken);
        RefreshToken revokedToken = new RefreshToken(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                tokenHash,
                FIXED_NOW.plusSeconds(3600),
                FIXED_NOW.minusSeconds(10),
                null,
                FIXED_NOW.minusSeconds(60),
                FIXED_NOW.minusSeconds(10)
        );
        when(refreshTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.of(revokedToken));

        useCase.execute(rawToken);

        verify(refreshTokenRepository, never()).markRevoked(any(), any(), any());
    }
}
