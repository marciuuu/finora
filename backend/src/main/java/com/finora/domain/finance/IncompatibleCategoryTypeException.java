package com.finora.domain.finance;

public class IncompatibleCategoryTypeException extends RuntimeException {

    public IncompatibleCategoryTypeException(String message) {
        super(message);
    }
}
