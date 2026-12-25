package com.finora.application.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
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
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AuthenticateUserUseCaseTest {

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
    private AuthenticateUserUseCase useCase;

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
        useCase = new AuthenticateUserUseCase(
                userRepository,
                passwordHasher,
                sessionIssuer,
                fixedClock
        );
    }

    @Test
    void authenticatesValidCredentialsAndIssuesTokens() {
        User existingUser = new User(
                UUID.randomUUID(),
                "Lucas Silva",
                new Email("lucas@finora.app"),
                "$2a$12$storedHash",
                FIXED_NOW.minusSeconds(3600),
                FIXED_NOW.minusSeconds(3600)
        );
        when(userRepository.findByEmail(new Email("lucas@finora.app"))).thenReturn(Optional.of(existingUser));
        when(passwordHasher.matches("Password123", "$2a$12$storedHash")).thenReturn(true);
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));
        when(accessTokenIssuer.generateAccessToken(existingUser)).thenReturn("jwt.access.token");
        when(accessTokenIssuer.accessTokenTtlSeconds()).thenReturn(900L);

        AuthSessionResult result = useCase.execute(
                new AuthenticateUserCommand("  LUCAS@Finora.APP ", "Password123")
        );

        assertThat(result.accessToken()).isEqualTo("jwt.access.token");
        assertThat(result.expiresInSeconds()).isEqualTo(900L);
        assertThat(result.user()).isEqualTo(existingUser);

        ArgumentCaptor<RefreshToken> tokenCaptor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(tokenCaptor.capture());
        assertThat(tokenCaptor.getValue().tokenHash())
                .isEqualTo(opaqueTokenService.hash(result.rawRefreshToken()));
    }

    @Test
    void throwsGenericInvalidCredentialsWhenUserNotFound() {
        when(userRepository.findByEmail(new Email("missing@finora.app"))).thenReturn(Optional.empty());
        when(passwordHasher.matches(anyString(), anyString())).thenReturn(false);

        assertThatThrownBy(() -> useCase.execute(
                new AuthenticateUserCommand("missing@finora.app", "Password123")
        ))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Credenciais inválidas.");

        verify(passwordHasher).matches(eq("Password123"), argThat(hash -> hash != null && hash.startsWith("$2a$12$")));
        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void throwsSameGenericInvalidCredentialsWhenPasswordDoesNotMatch() {
        User existingUser = new User(
                UUID.randomUUID(),
                "Lucas Silva",
                new Email("lucas@finora.app"),
                "$2a$12$storedHash",
                FIXED_NOW.minusSeconds(3600),
                FIXED_NOW.minusSeconds(3600)
        );
        when(userRepository.findByEmail(new Email("lucas@finora.app"))).thenReturn(Optional.of(existingUser));
        when(passwordHasher.matches("WrongPass123", "$2a$12$storedHash")).thenReturn(false);

        assertThatThrownBy(() -> useCase.execute(
                new AuthenticateUserCommand("lucas@finora.app", "WrongPass123")
        ))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Credenciais inválidas.");

        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void throwsGenericInvalidCredentialsWhenEmailFormatIsInvalid() {
        assertThatThrownBy(() -> useCase.execute(
                new AuthenticateUserCommand("not-an-email", "Password123")
        ))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Credenciais inválidas.");

        verify(userRepository, never()).findByEmail(any());
    }

    @Test
    void rejectsNullCommandAndBlankPasswordsWithoutQueryingRepositories() {
        assertThatThrownBy(() -> useCase.execute(null))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Credenciais inválidas.");
        assertThatThrownBy(() -> useCase.execute(new AuthenticateUserCommand("lucas@finora.app", null)))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Credenciais inválidas.");
        assertThatThrownBy(() -> useCase.execute(new AuthenticateUserCommand("lucas@finora.app", "   ")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Credenciais inválidas.");

        verify(userRepository, never()).findByEmail(any());
        verify(passwordHasher, never()).matches(anyString(), anyString());
    }
}
