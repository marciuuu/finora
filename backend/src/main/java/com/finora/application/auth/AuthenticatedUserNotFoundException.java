package com.finora.application.auth;

public class AuthenticatedUserNotFoundException extends RuntimeException {

    public AuthenticatedUserNotFoundException() {
        super("Usuário autenticado não encontrado.");
    }
}
