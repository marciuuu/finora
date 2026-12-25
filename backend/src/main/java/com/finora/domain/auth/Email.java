package com.finora.domain.auth;

import com.finora.domain.DomainValidationException;
import java.util.Locale;
import java.util.regex.Pattern;

public record Email(String value) {

    private static final int MAX_LENGTH = 255;
    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^[a-z0-9](?:[a-z0-9.!#$%&'*+/=?^_`{|}~-]{0,62}[a-z0-9])?"
                    + "@[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?(?:\\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)+$"
    );

    public Email {
        if (value == null || value.isBlank()) {
            throw new DomainValidationException("Email must not be blank.");
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        if (normalized.length() > MAX_LENGTH) {
            throw new DomainValidationException("Email must not exceed 255 characters.");
        }
        if (normalized.contains("..") || !EMAIL_PATTERN.matcher(normalized).matches()) {
            throw new DomainValidationException("Email format is invalid.");
        }
        value = normalized;
    }
}
