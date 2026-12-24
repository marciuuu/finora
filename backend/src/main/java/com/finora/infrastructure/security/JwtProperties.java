package com.finora.infrastructure.security;

import java.nio.charset.StandardCharsets;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "finora.security.jwt")
public record JwtProperties(
        String secret,
        String issuer,
        String audience,
        long accessTokenTtlSeconds
) {

    public static final int MIN_SECRET_BYTES = 32;
    public static final long MAX_ACCESS_TOKEN_TTL_SECONDS = 900L;

    public JwtProperties {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalArgumentException("JWT secret must be at least 32 bytes (256 bits).");
        }
        if (issuer == null || issuer.isBlank()) {
            throw new IllegalArgumentException("JWT issuer must not be blank.");
        }
        if (audience == null || audience.isBlank()) {
            throw new IllegalArgumentException("JWT audience must not be blank.");
        }
        if (accessTokenTtlSeconds <= 0 || accessTokenTtlSeconds > MAX_ACCESS_TOKEN_TTL_SECONDS) {
            throw new IllegalArgumentException("JWT access token TTL must be between 1 and 900 seconds.");
        }
    }

    @Override
    public String toString() {
        return "JwtProperties[secret=[REDACTED], issuer=" + issuer
                + ", audience=" + audience
                + ", accessTokenTtlSeconds=" + accessTokenTtlSeconds + "]";
    }
}
