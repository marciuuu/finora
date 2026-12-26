package com.finora.application.finance;

import com.finora.domain.finance.Money;
import com.finora.domain.finance.Transaction;
import com.finora.domain.finance.TransactionDate;
import com.finora.domain.finance.TransactionType;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.UUID;

final class TransactionFieldValidator {

    private TransactionFieldValidator() {
    }

    static TransactionType parseType(String rawType, List<ValidationFailure> errors) {
        if (rawType == null || rawType.isBlank()) {
            errors.add(new ValidationFailure("type", "Selecione o tipo da transação."));
            return null;
        }
        try {
            return TransactionType.valueOf(rawType.trim());
        } catch (IllegalArgumentException ex) {
            errors.add(new ValidationFailure("type", "Selecione o tipo da transação."));
            return null;
        }
    }

    static Money parseMoney(String rawAmount, List<ValidationFailure> errors) {
        try {
            return Money.of(rawAmount);
        } catch (IllegalArgumentException ex) {
            errors.add(new ValidationFailure("amount", "Informe um valor maior que zero."));
            return null;
        }
    }

    static UUID parseCategoryId(String rawCategoryId, List<ValidationFailure> errors) {
        if (rawCategoryId == null || rawCategoryId.isBlank()) {
            errors.add(new ValidationFailure("categoryId", "Selecione uma categoria."));
            return null;
        }
        try {
            return UUID.fromString(rawCategoryId.trim());
        } catch (IllegalArgumentException ex) {
            errors.add(new ValidationFailure("categoryId", "Selecione uma categoria."));
            return null;
        }
    }

    static TransactionDate parseOccurredAt(String rawOccurredAt, Clock clock, List<ValidationFailure> errors) {
        if (rawOccurredAt == null || rawOccurredAt.isBlank()) {
            errors.add(new ValidationFailure("occurredAt", "Verifique a data informada."));
            return null;
        }
        try {
            LocalDate parsed = LocalDate.parse(rawOccurredAt.trim());
            return TransactionDate.of(parsed, clock);
        } catch (DateTimeParseException | IllegalArgumentException ex) {
            errors.add(new ValidationFailure("occurredAt", "Verifique a data informada."));
            return null;
        }
    }

    static String validateDescription(String rawDescription, List<ValidationFailure> errors) {
        if (rawDescription == null || rawDescription.isBlank()) {
            return null;
        }
        String trimmed = rawDescription.trim();
        if (trimmed.length() > Transaction.MAX_DESCRIPTION_LENGTH) {
            errors.add(new ValidationFailure("description", "A descrição deve ter no máximo 200 caracteres."));
            return null;
        }
        return trimmed;
    }
}
