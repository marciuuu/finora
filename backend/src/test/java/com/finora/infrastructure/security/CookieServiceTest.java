package com.finora.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.servlet.http.Cookie;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseCookie;
import org.springframework.mock.web.MockHttpServletRequest;

class CookieServiceTest {

    @Test
    void createsSecureHttpOnlyRefreshCookieWithConfiguredAttributes() {
        AuthCookieProperties properties = new AuthCookieProperties(
                "finora_refresh_token",
                "/api/v1/auth",
                "Lax",
                true,
                604_800L
        );
        CookieService cookieService = new CookieService(properties);

        ResponseCookie cookie = cookieService.createRefreshCookie("opaque-refresh-value");

        assertThat(cookie.getName()).isEqualTo("finora_refresh_token");
        assertThat(cookie.getValue()).isEqualTo("opaque-refresh-value");
        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(cookie.isSecure()).isTrue();
        assertThat(cookie.getSameSite()).isEqualTo("Lax");
        assertThat(cookie.getPath()).isEqualTo("/api/v1/auth");
        assertThat(cookie.getMaxAge()).isEqualTo(Duration.ofSeconds(604_800L));
    }

    @Test
    void clearsRefreshCookieWithZeroMaxAge() {
        AuthCookieProperties properties = new AuthCookieProperties(
                "finora_refresh_token",
                "/api/v1/auth",
                "Lax",
                false,
                604_800L
        );
        CookieService cookieService = new CookieService(properties);

        ResponseCookie cleared = cookieService.clearRefreshCookie();

        assertThat(cleared.getName()).isEqualTo("finora_refresh_token");
        assertThat(cleared.getValue()).isEmpty();
        assertThat(cleared.isHttpOnly()).isTrue();
        assertThat(cleared.isSecure()).isFalse();
        assertThat(cleared.getSameSite()).isEqualTo("Lax");
        assertThat(cleared.getPath()).isEqualTo("/api/v1/auth");
        assertThat(cleared.getMaxAge()).isEqualTo(Duration.ZERO);
    }

    @Test
    void extractsRefreshTokenFromRequestCookies() {
        AuthCookieProperties properties = new AuthCookieProperties(
                "finora_refresh_token",
                "/api/v1/auth",
                "Lax",
                true,
                604_800L
        );
        CookieService cookieService = new CookieService(properties);

        MockHttpServletRequest requestWithCookie = new MockHttpServletRequest();
        requestWithCookie.setCookies(
                new Cookie("other_cookie", "abc"),
                new Cookie("finora_refresh_token", "token-123")
        );
        assertThat(cookieService.extractRefreshToken(requestWithCookie)).contains("token-123");

        MockHttpServletRequest emptyRequest = new MockHttpServletRequest();
        assertThat(cookieService.extractRefreshToken(emptyRequest)).isEmpty();

        MockHttpServletRequest blankCookieRequest = new MockHttpServletRequest();
        blankCookieRequest.setCookies(new Cookie("finora_refresh_token", "   "));
        assertThat(cookieService.extractRefreshToken(blankCookieRequest)).isEmpty();
    }

    @Test
    void rejectsBlankRawRefreshTokenWhenCreatingCookie() {
        AuthCookieProperties properties = new AuthCookieProperties(
                "finora_refresh_token",
                "/api/v1/auth",
                "Lax",
                true,
                604_800L
        );
        CookieService cookieService = new CookieService(properties);

        assertThatThrownBy(() -> cookieService.createRefreshCookie(null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> cookieService.createRefreshCookie("   "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void validatesAuthCookiePropertiesBoundaries() {
        assertThatThrownBy(() -> new AuthCookieProperties(" ", "/api/v1/auth", "Lax", true, 604_800L))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AuthCookieProperties("finora_refresh_token", " ", "Lax", true, 604_800L))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AuthCookieProperties("finora_refresh_token", "/api/v1/auth", " ", true, 604_800L))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AuthCookieProperties("finora_refresh_token", "/api/v1/auth", "Lax", true, 0L))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
