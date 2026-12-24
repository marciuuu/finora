package com.finora.domain.auth;

import java.util.UUID;

public final class RefreshTokenAlreadyRevokedException extends RuntimeException {

    private final UUID familyId;

    public RefreshTokenAlreadyRevokedException(UUID familyId) {
        super("Refresh token has already been revoked.");
        if (familyId == null) {
            throw new IllegalArgumentException("Family id must not be null.");
        }
        this.familyId = familyId;
    }

    public UUID familyId() {
        return familyId;
    }
}
