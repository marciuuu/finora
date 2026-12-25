package com.finora.infrastructure.web.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.finora.FinoraApplication;
import com.finora.infrastructure.security.RateLimitFilter;
import jakarta.servlet.http.Cookie;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@SpringBootTest(classes = FinoraApplication.class)
@AutoConfigureMockMvc
class AuthFlowIT {

    private static final String POSTGRES_IMAGE = "postgres:16-alpine";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(POSTGRES_IMAGE);

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("finora.security.jwt.secret", () -> "it-auth-flow-jwt-secret-key-at-least-32-bytes-01!");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RateLimitFilter rateLimitFilter;

    @BeforeEach
    void setUp() {
        rateLimitFilter.resetBuckets();
    }

    @AfterEach
    void cleanUp() {
        jdbcClient.sql("DELETE FROM users").update();
    }

    @Test
    void registerPersistsBcryptHashRejectsDuplicateEmailAndAuthenticates() throws Exception {
        MvcResult registerResult = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Lucas Silva",
                                  "email": "Lucas.Silva@Finora.APP",
                                  "password": "Password123"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("finora_refresh_token=")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("HttpOnly")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("SameSite=Lax")))
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andExpect(jsonPath("$.user.email").value("lucas.silva@finora.app"))
                .andReturn();

        String storedHash = jdbcClient.sql("SELECT password_hash FROM users WHERE email = :email")
                .param("email", "lucas.silva@finora.app")
                .query(String.class)
                .single();
        assertThat(storedHash).startsWith("$2").doesNotContain("Password123");

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Outro Nome",
                                  "email": "lucas.silva@finora.app",
                                  "password": "Password123"
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_REGISTERED"));

        JsonNode registerJson = objectMapper.readTree(registerResult.getResponse().getContentAsString());
        String accessToken = registerJson.get("accessToken").asText();

        mockMvc.perform(get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Lucas Silva"))
                .andExpect(jsonPath("$.email").value("lucas.silva@finora.app"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "lucas.silva@finora.app",
                                  "password": "WrongPassword9"
                                }
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                .andExpect(jsonPath("$.detail").value("Credenciais inválidas."));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "unknown@finora.app",
                                  "password": "WrongPassword9"
                                }
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                .andExpect(jsonPath("$.detail").value("Credenciais inválidas."));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "LUCAS.SILVA@finora.app",
                                  "password": "Password123"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("finora_refresh_token=")))
                .andExpect(jsonPath("$.accessToken").isNotEmpty());
    }

    @Test
    void refreshRotatesTokenAndRevokesEntireFamilyOnReuse() throws Exception {
        MvcResult registerResult = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Maria Souza",
                                  "email": "maria@finora.app",
                                  "password": "Password123"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String firstRefreshToken = extractCookieValue(registerResult, "finora_refresh_token");

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(new Cookie("finora_refresh_token", firstRefreshToken)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_HEADER_REQUIRED"));

        MvcResult rotateResult = mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("X-Requested-With", "finora-web")
                        .cookie(new Cookie("finora_refresh_token", firstRefreshToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andReturn();
        String secondRefreshToken = extractCookieValue(rotateResult, "finora_refresh_token");
        assertThat(secondRefreshToken).isNotBlank().isNotEqualTo(firstRefreshToken);

        // Reuse attack with already-revoked firstRefreshToken must revoke entire family
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("X-Requested-With", "finora-web")
                        .cookie(new Cookie("finora_refresh_token", firstRefreshToken)))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")))
                .andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"));

        Integer activeTokensInDb = jdbcClient.sql("SELECT COUNT(*) FROM refresh_tokens WHERE revoked_at IS NULL")
                .query(Integer.class)
                .single();
        assertThat(activeTokensInDb).isZero();

        // Previously valid secondRefreshToken is now also rejected due to family revocation
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("X-Requested-With", "finora-web")
                        .cookie(new Cookie("finora_refresh_token", secondRefreshToken)))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")))
                .andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"));
    }

    @Test
    void logoutRevokesTokenAndClearsCookie() throws Exception {
        MvcResult registerResult = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Carlos Lima",
                                  "email": "carlos@finora.app",
                                  "password": "Password123"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String refreshToken = extractCookieValue(registerResult, "finora_refresh_token");

        mockMvc.perform(post("/api/v1/auth/logout")
                        .header("X-Requested-With", "finora-web")
                        .cookie(new Cookie("finora_refresh_token", refreshToken)))
                .andExpect(status().isNoContent())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")));

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("X-Requested-With", "finora-web")
                        .cookie(new Cookie("finora_refresh_token", refreshToken)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"));
    }

    @Test
    void rateLimitBlocksExcessiveAuthRequestsWith429AndRetryAfter() throws Exception {
        for (int i = 0; i < 10; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .with(req -> {
                                req.setRemoteAddr("198.51.100.77");
                                return req;
                            })
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "email": "nobody@finora.app",
                                      "password": "Password123"
                                    }
                                    """))
                    .andExpect(status().isUnauthorized());
        }

        MvcResult throttled = mockMvc.perform(post("/api/v1/auth/login")
                        .with(req -> {
                            req.setRemoteAddr("198.51.100.77");
                            return req;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "nobody@finora.app",
                                  "password": "Password123"
                                }
                                """))
                .andExpect(status().isTooManyRequests())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("RATE_LIMIT_EXCEEDED"))
                .andReturn();

        String retryAfter = throttled.getResponse().getHeader(HttpHeaders.RETRY_AFTER);
        assertThat(retryAfter).isNotBlank();
        assertThat(Long.parseLong(retryAfter)).isGreaterThanOrEqualTo(1L);
    }

    @Test
    void registerRejectsDomainlessEmailAndOver72Utf8BytePasswordWith400ProblemDetail() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Ana Lima",
                                  "email": "a@b",
                                  "password": "Password123"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value("email"));

        String over72Utf8Bytes = "A1" + "é".repeat(36); // 38 chars, 74 UTF-8 bytes
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Ana Lima",
                                  "email": "ana@finora.app",
                                  "password": "%s"
                                }
                                """.formatted(over72Utf8Bytes)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value("password"));

        Integer persistedUsers = jdbcClient.sql("SELECT COUNT(*) FROM users")
                .query(Integer.class)
                .single();
        assertThat(persistedUsers).isZero();
    }

    @Test
    void refreshPersistsOnlySha256HashAndFamilyRevocationIsolatesOtherSessionFamilies() throws Exception {
        MvcResult registerResult = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Fernanda Costa",
                                  "email": "fernanda@finora.app",
                                  "password": "Password123"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String familyAToken1 = extractCookieValue(registerResult, "finora_refresh_token");

        MvcResult rotateFamilyAResult = mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("X-Requested-With", "finora-web")
                        .cookie(new Cookie("finora_refresh_token", familyAToken1)))
                .andExpect(status().isOk())
                .andReturn();
        String familyAToken2 = extractCookieValue(rotateFamilyAResult, "finora_refresh_token");

        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "fernanda@finora.app",
                                  "password": "Password123"
                                }
                                """))
                .andExpect(status().isOk())
                .andReturn();
        String familyBToken1 = extractCookieValue(loginResult, "finora_refresh_token");

        List<String> storedHashes = jdbcClient.sql("SELECT token_hash FROM refresh_tokens")
                .query(String.class)
                .list();
        assertThat(storedHashes)
                .hasSize(3)
                .allSatisfy(hash -> assertThat(hash).matches("^[0-9a-f]{64}$"))
                .doesNotContain(familyAToken1, familyAToken2, familyBToken1);

        // Reuse attack on Family A revokes Family A (including familyAToken2)
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("X-Requested-With", "finora-web")
                        .cookie(new Cookie("finora_refresh_token", familyAToken1)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"));

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("X-Requested-With", "finora-web")
                        .cookie(new Cookie("finora_refresh_token", familyAToken2)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"));

        // Family B (independent login session) remains valid and rotates normally
        MvcResult rotateFamilyBResult = mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("X-Requested-With", "finora-web")
                        .cookie(new Cookie("finora_refresh_token", familyBToken1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andReturn();
        String familyBToken2 = extractCookieValue(rotateFamilyBResult, "finora_refresh_token");
        assertThat(familyBToken2).isNotBlank().isNotEqualTo(familyBToken1);
    }

    private String extractCookieValue(MvcResult result, String cookieName) {
        String setCookieHeader = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        assertThat(setCookieHeader).isNotNull();
        String prefix = cookieName + "=";
        int start = setCookieHeader.indexOf(prefix);
        assertThat(start).isGreaterThanOrEqualTo(0);
        int valueStart = start + prefix.length();
        int end = setCookieHeader.indexOf(';', valueStart);
        return end > 0 ? setCookieHeader.substring(valueStart, end) : setCookieHeader.substring(valueStart);
    }
}
