package com.finora.application.auth;

public record RegisterUserCommand(String name, String email, String rawPassword) {

    @Override
    public String toString() {
        return "RegisterUserCommand[name=" + name + ", email=[REDACTED], rawPassword=[REDACTED]]";
    }
}
