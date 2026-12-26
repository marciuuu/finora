package com.finora.application.finance;

import java.util.List;

public class TransactionValidationException extends RuntimeException {

    private final List<ValidationFailure> errors;

    public TransactionValidationException(List<ValidationFailure> errors) {
        super("Verifique os campos destacados.");
        this.errors = List.copyOf(errors);
    }

    public List<ValidationFailure> errors() {
        return errors;
    }
}
