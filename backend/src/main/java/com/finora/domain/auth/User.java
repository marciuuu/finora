package com.finora.domain.auth;

import java.time.Instant;
import java.util.UUID;

public record User(
        UUID id,
        String name,
        Email email,
        String passwordHash,
        Instant createdAt,
        Instant updatedAt
) {

    private static final int MIN_NAME_LENGTH = 2;
    private static final int MAX_NAME_LENGTH = 100;

    public User {
        if (id == null) {
            throw new IllegalArgumentException("User id must not be null.");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("User name must not be blank.");
        }
        String normalizedName = name.trim();
        if (normalizedName.length() < MIN_NAME_LENGTH || normalizedName.length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException("User name length must be between 2 and 100 characters.");
        }
        if (email == null) {
            throw new IllegalArgumentException("User email must not be null.");
        }
        if (passwordHash == null || passwordHash.isBlank()) {
            throw new IllegalArgumentException("User password hash must not be blank.");
        }
        if (createdAt == null || updatedAt == null) {
            throw new IllegalArgumentException("User audit timestamps must not be null.");
        }
        name = normalizedName;
    }

    @Override
    public String toString() {
        return "User[id=" + id
                + ", name=" + name
                + ", email=" + email
                + ", passwordHash=[REDACTED]"
                + ", createdAt=" + createdAt
                + ", updatedAt=" + updatedAt + "]";
    }
}
