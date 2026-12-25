package com.finora.infrastructure.web.auth;

import com.finora.domain.auth.User;
import java.util.UUID;

public record UserResponse(UUID id, String name, String email) {

    public static UserResponse from(User user) {
        return new UserResponse(user.id(), user.name(), user.email().value());
    }
}
