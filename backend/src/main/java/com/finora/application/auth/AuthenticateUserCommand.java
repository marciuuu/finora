package com.finora.application.auth;

public record AuthenticateUserCommand(String email, String rawPassword) {

    @Override
    public String toString() {
        return "AuthenticateUserCommand[email=[REDACTED], rawPassword=[REDACTED]]";
    }
}
