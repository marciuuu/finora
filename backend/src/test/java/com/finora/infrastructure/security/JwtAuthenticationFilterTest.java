package com.finora.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.finora.domain.auth.Email;
import com.finora.domain.auth.User;
import jakarta.servlet.ServletException;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

class JwtAuthenticationFilterTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-04-12T15:00:00Z");

    private final JwtTokenService tokenService = new JwtTokenService(
            new JwtProperties(
                    "finora-test-jwt-secret-key-at-least-32-bytes-long!",
                    "finora-api",
                    "finora-web",
                    900L
            ),
            new ObjectMapper(),
            Clock.fixed(FIXED_NOW, ZoneOffset.UTC)
    );
    private final JwtAuthenticationFilter filter = new JwtAuthenticationFilter(tokenService);

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void populatesSecurityContextForValidBearerToken() throws ServletException, IOException {
        UUID userId = UUID.randomUUID();
        User user = new User(
                userId,
                "Lucas Silva",
                new Email("lucas@finora.app"),
                "$2a$12$abcdefghijklmnopqrstuuABCDEFGHIJKLMNOPQRSTUVWXYZ01234",
                FIXED_NOW,
                FIXED_NOW
        );
        String token = tokenService.generateAccessToken(user);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/transactions");
        request.addHeader("Authorization", "Bearer " + token);

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertThat(authentication).isNotNull();
        assertThat(authentication.isAuthenticated()).isTrue();
        assertThat(authentication.getPrincipal()).isEqualTo(new AuthenticatedUser(userId, "lucas@finora.app"));
    }

    @Test
    void leavesSecurityContextEmptyWhenTokenIsInvalidOrMissing() throws ServletException, IOException {
        MockHttpServletRequest missingHeaderRequest = new MockHttpServletRequest("GET", "/api/v1/transactions");
        filter.doFilter(missingHeaderRequest, new MockHttpServletResponse(), new MockFilterChain());
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();

        MockHttpServletRequest invalidTokenRequest = new MockHttpServletRequest("GET", "/api/v1/transactions");
        invalidTokenRequest.addHeader("Authorization", "Bearer invalid.jwt.token");
        filter.doFilter(invalidTokenRequest, new MockHttpServletResponse(), new MockFilterChain());
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void ignoresNonBearerAuthorizationScheme() throws ServletException, IOException {
        MockHttpServletRequest basicAuthRequest = new MockHttpServletRequest("GET", "/api/v1/transactions");
        basicAuthRequest.addHeader("Authorization", "Basic dXNlcjpwYXNz");

        filter.doFilter(basicAuthRequest, new MockHttpServletResponse(), new MockFilterChain());

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void leavesSecurityContextEmptyWhenBearerTokenIsExpired() throws ServletException, IOException {
        User user = new User(
                UUID.randomUUID(),
                "Lucas Silva",
                new Email("lucas@finora.app"),
                "$2a$12$abcdefghijklmnopqrstuuABCDEFGHIJKLMNOPQRSTUVWXYZ01234",
                FIXED_NOW,
                FIXED_NOW
        );
        JwtTokenService expiredIssuer = new JwtTokenService(
                new JwtProperties(
                        "finora-test-jwt-secret-key-at-least-32-bytes-long!",
                        "finora-api",
                        "finora-web",
                        900L
                ),
                new ObjectMapper(),
                Clock.fixed(FIXED_NOW.minusSeconds(901), ZoneOffset.UTC)
        );
        String expiredToken = expiredIssuer.generateAccessToken(user);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/transactions");
        request.addHeader("Authorization", "Bearer " + expiredToken);

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }
}
