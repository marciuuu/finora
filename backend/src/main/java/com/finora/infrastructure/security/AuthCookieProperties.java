package com.finora.infrastructure.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "finora.security.cookie")
public record AuthCookieProperties(
        String name,
        String path,
        String sameSite,
        boolean secure,
        long maxAgeSeconds
) {

    public AuthCookieProperties {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Cookie name must not be blank.");
        }
        if (path == null || path.isBlank()) {
            throw new IllegalArgumentException("Cookie path must not be blank.");
        }
        if (sameSite == null || sameSite.isBlank()) {
            throw new IllegalArgumentException("Cookie SameSite attribute must not be blank.");
        }
        if (maxAgeSeconds <= 0) {
            throw new IllegalArgumentException("Cookie maxAgeSeconds must be positive.");
        }
    }
}
