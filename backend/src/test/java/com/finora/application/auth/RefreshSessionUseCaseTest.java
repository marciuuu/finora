package com.finora.application.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.finora.domain.auth.Email;
import com.finora.domain.auth.RefreshToken;
import com.finora.domain.auth.RefreshTokenRepository;
import com.finora.domain.auth.User;
import com.finora.domain.auth.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RefreshSessionUseCaseTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-04-15T12:00:00Z");
    private static final long REFRESH_TTL_SECONDS = 604_800L;

    @Mock
    private UserRepository userRepository;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @Mock
    private AccessTokenIssuer accessTokenIssuer;

    private OpaqueTokenService opaqueTokenService;
    private RefreshSessionUseCase useCase;

    @BeforeEach
    void setUp() {
        opaqueTokenService = new OpaqueTokenService();
        Clock fixedClock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
        SessionIssuer sessionIssuer = new SessionIssuer(
                refreshTokenRepository,
                accessTokenIssuer,
                opaqueTokenService,
                REFRESH_TTL_SECONDS
        );
        useCase = new RefreshSessionUseCase(
                userRepository,
                refreshTokenRepository,
                opaqueTokenService,
                sessionIssuer,
                fixedClock
        );
    }

    @Test
    void rotatesActiveRefreshTokenWithinSameFamily() {
        String rawToken = opaqueTokenService.generateRawToken();
        String tokenHash = opaqueTokenService.hash(rawToken);
        UUID userId = UUID.randomUUID();
        UUID familyId = UUID.randomUUID();
        RefreshToken existingToken = new RefreshToken(
                UUID.randomUUID(),
                userId,
                familyId,
                tokenHash,
                FIXED_NOW.plusSeconds(3600),
                null,
                null,
                FIXED_NOW.minusSeconds(3600),
                FIXED_NOW.minusSeconds(3600)
        );
        User user = new User(
                userId,
                "Lucas Silva",
                new Email("lucas@finora.app"),
                "$2a$12$storedHash",
                FIXED_NOW.minusSeconds(7200),
                FIXED_NOW.minusSeconds(7200)
        );

        when(refreshTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.of(existingToken));
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));
        when(refreshTokenRepository.markRevoked(any(), any(), any())).thenReturn(true);
        when(accessTokenIssuer.generateAccessToken(user)).thenReturn("new.jwt.token");
        when(accessTokenIssuer.accessTokenTtlSeconds()).thenReturn(900L);

        AuthSessionResult result = useCase.execute(rawToken);

        assertThat(result.accessToken()).isEqualTo("new.jwt.token");
        assertThat(result.rawRefreshToken()).isNotEqualTo(rawToken);
        assertThat(result.user()).isEqualTo(user);

        ArgumentCaptor<RefreshToken> savedCaptor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(savedCaptor.capture());
        RefreshToken replacement = savedCaptor.getValue();
        assertThat(replacement.familyId()).isEqualTo(familyId);
        assertThat(replacement.userId()).isEqualTo(userId);
        assertThat(replacement.tokenHash()).isEqualTo(opaqueTokenService.hash(result.rawRefreshToken()));
        verify(refreshTokenRepository).markRevoked(existingToken.id(), FIXED_NOW, replacement.id());
    }

    @Test
    void revokesEntireFamilyWhenRevokedTokenIsReused() {
        String rawToken = opaqueTokenService.generateRawToken();
        String tokenHash = opaqueTokenService.hash(rawToken);
        UUID familyId = UUID.randomUUID();
        RefreshToken revokedToken = new RefreshToken(
                UUID.randomUUID(),
                UUID.randomUUID(),
                familyId,
                tokenHash,
                FIXED_NOW.plusSeconds(3600),
                FIXED_NOW.minusSeconds(60),
                UUID.randomUUID(),
                FIXED_NOW.minusSeconds(3600),
                FIXED_NOW.minusSeconds(60)
        );

        when(refreshTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.of(revokedToken));

        assertThatThrownBy(() -> useCase.execute(rawToken))
                .isInstanceOf(InvalidRefreshTokenException.class);

        verify(refreshTokenRepository).revokeFamily(familyId, FIXED_NOW);
        verify(refreshTokenRepository, never()).save(any());
        verify(accessTokenIssuer, never()).generateAccessToken(any());
    }

    @Test
    void revokesEntireFamilyOnConcurrentRotationRace() {
        String rawToken = opaqueTokenService.generateRawToken();
        String tokenHash = opaqueTokenService.hash(rawToken);
        UUID userId = UUID.randomUUID();
        UUID familyId = UUID.randomUUID();
        RefreshToken existingToken = new RefreshToken(
                UUID.randomUUID(),
                userId,
                familyId,
                tokenHash,
                FIXED_NOW.plusSeconds(3600),
                null,
                null,
                FIXED_NOW.minusSeconds(3600),
                FIXED_NOW.minusSeconds(3600)
        );
        User user = new User(
                userId,
                "Lucas Silva",
                new Email("lucas@finora.app"),
                "$2a$12$storedHash",
                FIXED_NOW.minusSeconds(7200),
                FIXED_NOW.minusSeconds(7200)
        );

        when(refreshTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.of(existingToken));
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));
        when(refreshTokenRepository.markRevoked(any(), any(), any())).thenReturn(false);

        assertThatThrownBy(() -> useCase.execute(rawToken))
                .isInstanceOf(InvalidRefreshTokenException.class);

        verify(refreshTokenRepository).revokeFamily(familyId, FIXED_NOW);
        verify(accessTokenIssuer, never()).generateAccessToken(any());
    }

    @Test
    void rejectsExpiredRefreshTokenWithoutRevokingFamily() {
        String rawToken = opaqueTokenService.generateRawToken();
        String tokenHash = opaqueTokenService.hash(rawToken);
        RefreshToken expiredToken = new RefreshToken(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                tokenHash,
                FIXED_NOW.minusSeconds(1),
                null,
                null,
                FIXED_NOW.minusSeconds(3600),
                FIXED_NOW.minusSeconds(3600)
        );

        when(refreshTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.of(expiredToken));

        assertThatThrownBy(() -> useCase.execute(rawToken))
                .isInstanceOf(InvalidRefreshTokenException.class);

        verify(refreshTokenRepository, never()).revokeFamily(any(), any());
        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void rejectsMissingOrUnknownRefreshToken() {
        assertThatThrownBy(() -> useCase.execute(null))
                .isInstanceOf(InvalidRefreshTokenException.class);
        assertThatThrownBy(() -> useCase.execute("   "))
                .isInstanceOf(InvalidRefreshTokenException.class);

        String unknownRaw = opaqueTokenService.generateRawToken();
        when(refreshTokenRepository.findByTokenHash(opaqueTokenService.hash(unknownRaw)))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(unknownRaw))
                .isInstanceOf(InvalidRefreshTokenException.class);
    }

    @Test
    void rejectsRefreshTokenAtExactExpirationBoundaryWithoutRevokingFamily() {
        String rawToken = opaqueTokenService.generateRawToken();
        String tokenHash = opaqueTokenService.hash(rawToken);
        RefreshToken tokenExpiringNow = new RefreshToken(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                tokenHash,
                FIXED_NOW,
                null,
                null,
                FIXED_NOW.minusSeconds(3600),
                FIXED_NOW.minusSeconds(3600)
        );

        when(refreshTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.of(tokenExpiringNow));

        assertThatThrownBy(() -> useCase.execute(rawToken))
                .isInstanceOf(InvalidRefreshTokenException.class);

        verify(refreshTokenRepository, never()).revokeFamily(any(), any());
        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void rejectsRefreshTokenWhenOwnerUserNoLongerExists() {
        String rawToken = opaqueTokenService.generateRawToken();
        String tokenHash = opaqueTokenService.hash(rawToken);
        UUID missingUserId = UUID.randomUUID();
        RefreshToken activeToken = new RefreshToken(
                UUID.randomUUID(),
                missingUserId,
                UUID.randomUUID(),
                tokenHash,
                FIXED_NOW.plusSeconds(3600),
                null,
                null,
                FIXED_NOW.minusSeconds(3600),
                FIXED_NOW.minusSeconds(3600)
        );

        when(refreshTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.of(activeToken));
        when(userRepository.findById(missingUserId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(rawToken))
                .isInstanceOf(InvalidRefreshTokenException.class);

        verify(refreshTokenRepository, never()).save(any());
        verify(refreshTokenRepository, never()).revokeFamily(any(), any());
    }
}
