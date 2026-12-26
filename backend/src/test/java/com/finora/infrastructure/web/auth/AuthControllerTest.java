package com.finora.infrastructure.web.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.finora.FinoraApplication;
import com.finora.application.auth.AuthSessionResult;
import com.finora.application.auth.AuthenticateUserCommand;
import com.finora.application.auth.AuthenticateUserUseCase;
import com.finora.application.auth.AuthenticatedUserNotFoundException;
import com.finora.application.auth.EmailAlreadyRegisteredException;
import com.finora.application.auth.GetCurrentUserUseCase;
import com.finora.application.auth.InvalidCredentialsException;
import com.finora.application.auth.InvalidRefreshTokenException;
import com.finora.application.auth.LogoutUseCase;
import com.finora.application.auth.RefreshSessionUseCase;
import com.finora.application.auth.RegisterUserCommand;
import com.finora.application.auth.RegisterUserUseCase;
import com.finora.domain.DomainValidationException;
import com.finora.domain.auth.Email;
import com.finora.domain.auth.User;
import com.finora.infrastructure.security.JwtTokenService;
import com.finora.infrastructure.security.RateLimitFilter;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(classes = FinoraApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("bootstrap-test")
class AuthControllerTest {

    @MockitoBean
    private JdbcClient jdbcClient;

    @MockitoBean
    private TransactionOperations transactionOperations;

    @MockitoBean
    private PlatformTransactionManager transactionManager;

    @MockitoBean
    private RegisterUserUseCase registerUserUseCase;

    @MockitoBean
    private AuthenticateUserUseCase authenticateUserUseCase;

    @MockitoBean
    private RefreshSessionUseCase refreshSessionUseCase;

    @MockitoBean
    private LogoutUseCase logoutUseCase;

    @MockitoBean
    private GetCurrentUserUseCase getCurrentUserUseCase;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenService jwtTokenService;

    @Autowired
    private RateLimitFilter rateLimitFilter;

    @BeforeEach
    void setUp() {
        rateLimitFilter.resetBuckets();
    }

    @Test
    void registerReturns201WithAccessTokenAndHttpOnlyRefreshCookie() throws Exception {
        User user = sampleUser();
        when(registerUserUseCase.execute(any(RegisterUserCommand.class)))
                .thenReturn(new AuthSessionResult("jwt.token", 900L, "raw-refresh-token", user));

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Lucas Silva",
                                  "email": "lucas@finora.app",
                                  "password": "Password123"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("finora_refresh_token=raw-refresh-token")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("HttpOnly")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("SameSite=Lax")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Path=/api/v1/auth")))
                .andExpect(jsonPath("$.accessToken").value("jwt.token"))
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andExpect(jsonPath("$.user.id").value(user.id().toString()))
                .andExpect(jsonPath("$.user.name").value("Lucas Silva"))
                .andExpect(jsonPath("$.user.email").value("lucas@finora.app"));
    }

    @Test
    void registerReturns409ProblemDetailOnDuplicateEmail() throws Exception {
        when(registerUserUseCase.execute(any(RegisterUserCommand.class)))
                .thenThrow(new EmailAlreadyRegisteredException());

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Lucas Silva",
                                  "email": "lucas@finora.app",
                                  "password": "Password123"
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_REGISTERED"));
    }

    @Test
    void registerReturns400ProblemDetailWithFieldErrorsWhenInvalid() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "A",
                                  "email": "invalid-email",
                                  "password": "short"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors").isArray());

        verifyNoInteractions(registerUserUseCase);
    }

    @Test
    void registerReturns400ProblemDetailForEmailWithoutDotLikeUserAtLocalhost() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Lucas Silva",
                                  "email": "user@localhost",
                                  "password": "Password123"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.correlationId").isNotEmpty())
                .andExpect(jsonPath("$.errors[0].field").value("email"));

        verifyNoInteractions(registerUserUseCase);
    }

    @Test
    void registerReturns400ProblemDetailWhenDomainThrowsDomainValidationException() throws Exception {
        when(registerUserUseCase.execute(any(RegisterUserCommand.class)))
                .thenThrow(new DomainValidationException("Email format is invalid."));

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Lucas Silva",
                                  "email": "lucas@finora.app",
                                  "password": "Password123"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.correlationId").isNotEmpty())
                .andExpect(jsonPath("$.detail").value("Verifique os campos destacados."));
    }

    @Test
    void unexpectedIllegalArgumentExceptionFromPersistenceReturns500ProblemDetail() throws Exception {
        when(registerUserUseCase.execute(any(RegisterUserCommand.class)))
                .thenThrow(new IllegalArgumentException("Corrupted persisted value"));

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Lucas Silva",
                                  "email": "lucas@finora.app",
                                  "password": "Password123"
                                }
                                """))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INTERNAL_SERVER_ERROR"))
                .andExpect(jsonPath("$.correlationId").isNotEmpty());
    }

    @Test
    void registerReturns400ProblemDetailWhenPasswordExceeds72Utf8Bytes() throws Exception {
        String multibytePassword = "A1" + "é".repeat(36); // 38 chars, 74 UTF-8 bytes

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Lucas Silva",
                                  "email": "lucas@finora.app",
                                  "password": "%s"
                                }
                                """.formatted(multibytePassword)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.correlationId").isNotEmpty())
                .andExpect(jsonPath("$.errors[0].field").value("password"));

        verifyNoInteractions(registerUserUseCase);
    }

    @Test
    void loginReturns200WithCookieAnd401GenericOnInvalidCredentials() throws Exception {
        User user = sampleUser();
        when(authenticateUserUseCase.execute(any(AuthenticateUserCommand.class)))
                .thenReturn(new AuthSessionResult("jwt.login", 900L, "login-refresh", user));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "lucas@finora.app",
                                  "password": "Password123"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("finora_refresh_token=login-refresh")))
                .andExpect(jsonPath("$.accessToken").value("jwt.login"));

        when(authenticateUserUseCase.execute(any(AuthenticateUserCommand.class)))
                .thenThrow(new InvalidCredentialsException());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "lucas@finora.app",
                                  "password": "WrongPassword1"
                                }
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                .andExpect(jsonPath("$.detail").value("Credenciais inválidas."));
    }

    @Test
    void refreshRequiresRequestedWithHeaderRotatesCookieAndClearsCookieOn401() throws Exception {
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(new Cookie("finora_refresh_token", "old-refresh")))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("CSRF_HEADER_REQUIRED"));

        verifyNoInteractions(refreshSessionUseCase);

        User user = sampleUser();
        when(refreshSessionUseCase.execute("old-refresh"))
                .thenReturn(new AuthSessionResult("jwt.rotated", 900L, "new-refresh", user));

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("X-Requested-With", "finora-web")
                        .cookie(new Cookie("finora_refresh_token", "old-refresh")))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("finora_refresh_token=new-refresh")))
                .andExpect(jsonPath("$.accessToken").value("jwt.rotated"));

        when(refreshSessionUseCase.execute("reused-refresh"))
                .thenThrow(new InvalidRefreshTokenException());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("X-Requested-With", "finora-web")
                        .cookie(new Cookie("finora_refresh_token", "reused-refresh")))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"));
    }

    @Test
    void logoutRequiresRequestedWithHeaderRevokesTokenAndClearsCookie() throws Exception {
        mockMvc.perform(post("/api/v1/auth/logout")
                        .cookie(new Cookie("finora_refresh_token", "active-refresh")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_HEADER_REQUIRED"));

        mockMvc.perform(post("/api/v1/auth/logout")
                        .header("X-Requested-With", "finora-web")
                        .cookie(new Cookie("finora_refresh_token", "active-refresh")))
                .andExpect(status().isNoContent())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")));

        verify(logoutUseCase).execute("active-refresh");
    }

    @Test
    void meReturnsAuthenticatedUserProfile() throws Exception {
        User user = sampleUser();
        String token = jwtTokenService.generateAccessToken(user);
        when(getCurrentUserUseCase.execute(user.id())).thenReturn(user);

        mockMvc.perform(get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(user.id().toString()))
                .andExpect(jsonPath("$.name").value("Lucas Silva"))
                .andExpect(jsonPath("$.email").value("lucas@finora.app"));
    }

    @Test
    void meReturns401ProblemDetailWhenAuthenticatedUserNoLongerExists() throws Exception {
        User user = sampleUser();
        String token = jwtTokenService.generateAccessToken(user);
        when(getCurrentUserUseCase.execute(user.id())).thenThrow(new AuthenticatedUserNotFoundException());

        mockMvc.perform(get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.correlationId").isNotEmpty());
    }

    @Test
    void rejectsWrongRequestedWithHeaderValueOnRefreshAndLogout() throws Exception {
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("X-Requested-With", "XMLHttpRequest")
                        .cookie(new Cookie("finora_refresh_token", "old-refresh")))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("CSRF_HEADER_REQUIRED"));

        mockMvc.perform(post("/api/v1/auth/logout")
                        .header("X-Requested-With", "FINORA-WEB")
                        .cookie(new Cookie("finora_refresh_token", "active-refresh")))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("CSRF_HEADER_REQUIRED"));

        verifyNoInteractions(refreshSessionUseCase);
        verifyNoInteractions(logoutUseCase);
    }

    @Test
    void refreshWithoutCookieReturns401AndClearsCookie() throws Exception {
        when(refreshSessionUseCase.execute(null)).thenThrow(new InvalidRefreshTokenException());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("X-Requested-With", "finora-web"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"));
    }

    @Test
    void logoutWithoutCookieReturns204AndClearsCookieIdempotently() throws Exception {
        mockMvc.perform(post("/api/v1/auth/logout")
                        .header("X-Requested-With", "finora-web"))
                .andExpect(status().isNoContent())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")));

        verify(logoutUseCase).execute(null);
    }

    @Test
    void loginReturns400ProblemDetailWhenEmailOrPasswordIsBlank() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "   ",
                                  "password": ""
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors").isArray());

        verifyNoInteractions(authenticateUserUseCase);
    }

    @Test
    void requestDtosRedactEmailAndPasswordInToString() {
        RegisterRequest registerRequest = new RegisterRequest("Lucas Silva", "lucas@finora.app", "SecretPass123");
        LoginRequest loginRequest = new LoginRequest("lucas@finora.app", "SecretPass123");

        assertThat(registerRequest.toString())
                .doesNotContain("lucas@finora.app")
                .doesNotContain("SecretPass123");
        assertThat(loginRequest.toString())
                .doesNotContain("lucas@finora.app")
                .doesNotContain("SecretPass123");
    }

    private User sampleUser() {
        Instant now = Instant.now();
        return new User(
                UUID.randomUUID(),
                "Lucas Silva",
                new Email("lucas@finora.app"),
                "$2a$12$abcdefghijklmnopqrstuuABCDEFGHIJKLMNOPQRSTUVWXYZ01234",
                now,
                now
        );
    }
}
