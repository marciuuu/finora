package com.finora.application.auth;

import com.finora.domain.auth.User;

public record AuthSessionResult(
        String accessToken,
        long expiresInSeconds,
        String rawRefreshToken,
        User user
) {

    public AuthSessionResult {
        if (accessToken == null || accessToken.isBlank()) {
            throw new IllegalArgumentException("Access token must not be blank.");
        }
        if (expiresInSeconds <= 0) {
            throw new IllegalArgumentException("Access token expiration must be positive.");
        }
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new IllegalArgumentException("Raw refresh token must not be blank.");
        }
        if (user == null) {
            throw new IllegalArgumentException("User must not be null.");
        }
    }

    @Override
    public String toString() {
        return "AuthSessionResult[accessToken=[REDACTED], expiresInSeconds=" + expiresInSeconds
                + ", rawRefreshToken=[REDACTED], userId=" + user.id() + "]";
    }
}
