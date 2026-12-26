package com.finora.infrastructure.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "finora.security.rate-limit")
public record RateLimitProperties(
        boolean enabled,
        int authRequestsPerMinute,
        int transactionMutationsPerMinute
) {

    public RateLimitProperties {
        if (authRequestsPerMinute <= 0) {
            throw new IllegalArgumentException("authRequestsPerMinute must be positive.");
        }
        if (transactionMutationsPerMinute <= 0) {
            throw new IllegalArgumentException("transactionMutationsPerMinute must be positive.");
        }
    }
}
