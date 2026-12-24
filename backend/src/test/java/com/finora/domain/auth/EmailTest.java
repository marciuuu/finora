package com.finora.domain.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class EmailTest {

    @Test
    void normalizesWhitespaceAndLowercase() {
        Email email = new Email("  Lucas.Silva+finora@Example.COM  ");

        assertThat(email.value()).isEqualTo("lucas.silva+finora@example.com");
    }

    @Test
    void acceptsValidEmailAtMaximumLength() {
        String localPart = "a".repeat(64);
        String domainLabel = "b".repeat(60);
        // 64 + 1 (@) + 60 + 1 (.) + 60 + 1 (.) + 60 + 1 (.) + 7 (com.org) = 255
        String raw = localPart + "@" + domainLabel + "." + domainLabel + "." + domainLabel + ".com.org";
        assertThat(raw).hasSize(255);

        Email email = new Email(raw);

        assertThat(email.value()).isEqualTo(raw);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
        "   ",
        "plainaddress",
        "@example.com",
        "lucas@",
        "lucas@localhost",
        "lucas@.com",
        "lucas@example..com",
        "lucas silva@example.com",
        "lucas@@example.com",
        ".lucas@example.com",
        "lucas.@example.com",
        "lu..cas@example.com"
    })
    void rejectsInvalidEmails(String invalidEmail) {
        assertThatThrownBy(() -> new Email(invalidEmail))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsEmailExceeding255Characters() {
        String tooLong = "a".repeat(245) + "@example.com";
        assertThat(tooLong.length()).isGreaterThan(255);

        assertThatThrownBy(() -> new Email(tooLong))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
