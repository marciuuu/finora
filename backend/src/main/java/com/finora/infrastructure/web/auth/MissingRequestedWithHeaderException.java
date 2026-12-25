package com.finora.infrastructure.web.auth;

public class MissingRequestedWithHeaderException extends RuntimeException {

    public MissingRequestedWithHeaderException() {
        super("Cabeçalho de segurança X-Requested-With ausente ou inválido.");
    }
}
