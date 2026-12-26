package com.finora.application.finance;

public class TransactionNotFoundException extends RuntimeException {

    public TransactionNotFoundException() {
        super("O recurso solicitado não foi encontrado.");
    }
}
