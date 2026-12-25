package com.finora.infrastructure.web.auth;

import com.finora.application.auth.AuthSessionResult;

public record AuthResponse(String accessToken, long expiresIn, UserResponse user) {

    public static AuthResponse from(AuthSessionResult result) {
        return new AuthResponse(
                result.accessToken(),
                result.expiresInSeconds(),
                UserResponse.from(result.user())
        );
    }

    @Override
    public String toString() {
        return "AuthResponse[accessToken=[REDACTED], expiresIn=" + expiresIn + ", userId=" + user.id() + "]";
    }
}
