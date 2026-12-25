package com.finora.application.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.finora.domain.auth.Email;
import com.finora.domain.auth.PasswordHasher;
import com.finora.domain.auth.RefreshToken;
import com.finora.domain.auth.RefreshTokenRepository;
import com.finora.domain.auth.User;
import com.finora.domain.auth.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

@ExtendWith(MockitoExtension.class)
class RegisterUserUseCaseTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-04-15T12:00:00Z");
    private static final long REFRESH_TTL_SECONDS = 604_800L;

    @Mock
    private UserRepository userRepository;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @Mock
    private PasswordHasher passwordHasher;

    @Mock
    private AccessTokenIssuer accessTokenIssuer;

    private OpaqueTokenService opaqueTokenService;
    private RegisterUserUseCase useCase;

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
        useCase = new RegisterUserUseCase(
                userRepository,
                passwordHasher,
                sessionIssuer,
                fixedClock
        );
    }

    @Test
    void registersUserWithHashedPasswordAndIssuesSessionTokens() {
        when(userRepository.existsByEmail(new Email("lucas@finora.app"))).thenReturn(false);
        when(passwordHasher.hash("Password123")).thenReturn("$2a$12$hashedPasswordValue");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));
        when(accessTokenIssuer.generateAccessToken(any(User.class))).thenReturn("jwt.access.token");
        when(accessTokenIssuer.accessTokenTtlSeconds()).thenReturn(900L);

        AuthSessionResult result = useCase.execute(
                new RegisterUserCommand("  Lucas Silva  ", "  LUCAS@Finora.APP ", "Password123")
        );

        assertThat(result.accessToken()).isEqualTo("jwt.access.token");
        assertThat(result.expiresInSeconds()).isEqualTo(900L);
        assertThat(result.rawRefreshToken()).isNotBlank();
        assertThat(result.user().name()).isEqualTo("Lucas Silva");
        assertThat(result.user().email().value()).isEqualTo("lucas@finora.app");
        assertThat(result.toString())
                .doesNotContain("jwt.access.token")
                .doesNotContain(result.rawRefreshToken());

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        assertThat(userCaptor.getValue().passwordHash()).isEqualTo("$2a$12$hashedPasswordValue");
        assertThat(userCaptor.getValue().passwordHash()).doesNotContain("Password123");

        ArgumentCaptor<RefreshToken> tokenCaptor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(tokenCaptor.capture());
        RefreshToken savedToken = tokenCaptor.getValue();
        assertThat(savedToken.userId()).isEqualTo(result.user().id());
        assertThat(savedToken.tokenHash()).isEqualTo(opaqueTokenService.hash(result.rawRefreshToken()));
        assertThat(savedToken.expiresAt()).isEqualTo(FIXED_NOW.plusSeconds(REFRESH_TTL_SECONDS));
        assertThat(savedToken.isRevoked()).isFalse();
    }

    @Test
    void rejectsDuplicateEmailWithoutPersistingUserOrToken() {
        when(userRepository.existsByEmail(new Email("lucas@finora.app"))).thenReturn(true);

        assertThatThrownBy(() -> useCase.execute(
                new RegisterUserCommand("Lucas Silva", "LUCAS@finora.app", "Password123")
        )).isInstanceOf(EmailAlreadyRegisteredException.class);

        verify(userRepository, never()).save(any());
        verify(refreshTokenRepository, never()).save(any());
        verify(passwordHasher, never()).hash(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"short1A", "onlyletters", "12345678", "        "})
    void rejectsWeakPassword(String weakPassword) {
        assertThatThrownBy(() -> useCase.execute(
                new RegisterUserCommand("Lucas Silva", "lucas@finora.app", weakPassword)
        )).isInstanceOf(IllegalArgumentException.class);

        verify(userRepository, never()).save(any());
    }

    @Test
    void rejectsPasswordExceeding72Utf8BytesEvenWhenUnder72Chars() {
        String accentedOver72Bytes = "A1" + "é".repeat(36); // 38 chars, 74 UTF-8 bytes
        String emojiOver72Bytes = "A1" + "\uD83D\uDD12".repeat(18); // 38 UTF-16 chars, 74 UTF-8 bytes

        assertThatThrownBy(() -> useCase.execute(
                new RegisterUserCommand("Lucas Silva", "lucas@finora.app", accentedOver72Bytes)
        )).isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> useCase.execute(
                new RegisterUserCommand("Lucas Silva", "lucas@finora.app", emojiOver72Bytes)
        )).isInstanceOf(IllegalArgumentException.class);

        verify(userRepository, never()).save(any());
    }

    @Test
    void acceptsPasswordAtExact72Utf8BytesBoundary() {
        String exact72Bytes = "A1" + "é".repeat(35); // 37 chars, 72 UTF-8 bytes
        when(userRepository.existsByEmail(new Email("lucas@finora.app"))).thenReturn(false);
        when(passwordHasher.hash(exact72Bytes)).thenReturn("$2a$12$hashedPasswordValue");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));
        when(accessTokenIssuer.generateAccessToken(any(User.class))).thenReturn("jwt.access.token");
        when(accessTokenIssuer.accessTokenTtlSeconds()).thenReturn(900L);

        AuthSessionResult result = useCase.execute(
                new RegisterUserCommand("Lucas Silva", "lucas@finora.app", exact72Bytes)
        );

        assertThat(result.accessToken()).isEqualTo("jwt.access.token");
    }

    @Test
    void translatesConcurrentDataIntegrityViolationIntoEmailAlreadyRegisteredException() {
        when(userRepository.existsByEmail(new Email("lucas@finora.app"))).thenReturn(false);
        when(passwordHasher.hash("Password123")).thenReturn("$2a$12$hashedPasswordValue");
        when(userRepository.save(any(User.class))).thenThrow(new DataIntegrityViolationException("uq_users_email"));

        assertThatThrownBy(() -> useCase.execute(
                new RegisterUserCommand("Lucas Silva", "lucas@finora.app", "Password123")
        )).isInstanceOf(EmailAlreadyRegisteredException.class);

        verify(refreshTokenRepository, never()).save(any());
        verify(accessTokenIssuer, never()).generateAccessToken(any());
    }

    @Test
    void rejectsNullPassword() {
        assertThatThrownBy(() -> useCase.execute(
                new RegisterUserCommand("Lucas Silva", "lucas@finora.app", null)
        )).isInstanceOf(IllegalArgumentException.class);

        verify(userRepository, never()).save(any());
    }

    @Test
    void acceptsPasswordAtMinimumEightCharacterBoundary() {
        when(userRepository.existsByEmail(new Email("lucas@finora.app"))).thenReturn(false);
        when(passwordHasher.hash("Abcdef12")).thenReturn("$2a$12$hashedPasswordValue");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));
        when(accessTokenIssuer.generateAccessToken(any(User.class))).thenReturn("jwt.access.token");
        when(accessTokenIssuer.accessTokenTtlSeconds()).thenReturn(900L);

        AuthSessionResult result = useCase.execute(
                new RegisterUserCommand("Lucas Silva", "lucas@finora.app", "Abcdef12")
        );

        assertThat(result.accessToken()).isEqualTo("jwt.access.token");
    }
}
