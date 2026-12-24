package com.finora.infrastructure.security;

import java.util.UUID;

public record AuthenticatedUser(UUID userId, String email) {

    public AuthenticatedUser {
        if (userId == null) {
            throw new IllegalArgumentException("Authenticated user id must not be null.");
        }
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("Authenticated user email must not be blank.");
        }
    }
}
