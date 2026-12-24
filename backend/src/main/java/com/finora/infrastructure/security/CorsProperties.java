package com.finora.infrastructure.security;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "finora.security.cors")
public record CorsProperties(List<String> allowedOrigins) {

    public CorsProperties {
        if (allowedOrigins == null || allowedOrigins.isEmpty()) {
            throw new IllegalArgumentException("CORS allowed origins must not be empty.");
        }
        for (String origin : allowedOrigins) {
            if (origin == null || origin.isBlank() || "*".equals(origin.trim())) {
                throw new IllegalArgumentException("CORS allowed origins must be explicit and cannot contain '*'.");
            }
        }
        allowedOrigins = List.copyOf(allowedOrigins);
    }
}
