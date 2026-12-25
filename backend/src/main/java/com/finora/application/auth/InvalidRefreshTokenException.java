package com.finora.application.auth;

public class InvalidRefreshTokenException extends RuntimeException {

    public InvalidRefreshTokenException() {
        super("Sessão expirada ou inválida. Faça login novamente.");
    }
}
