package com.finora.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class BcryptPasswordHasherTest {

    private final BcryptPasswordHasher hasher = new BcryptPasswordHasher();

    @Test
    void hashesPasswordWithCostAtLeast12AndVerifiesMatch() {
        String rawPassword = "Password123!";

        String hashed = hasher.hash(rawPassword);

        assertThat(hashed).isNotEqualTo(rawPassword);
        assertThat(hashed).matches("^\\$2[aby]\\$1[2-9]\\$.+");
        assertThat(hasher.matches(rawPassword, hashed)).isTrue();
        assertThat(hasher.matches("WrongPassword123!", hashed)).isFalse();
    }

    @Test
    void rejectsStrengthLowerThan12() {
        assertThatThrownBy(() -> new BcryptPasswordHasher(11))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void rejectsBlankRawPasswordOnHash(String invalidPassword) {
        assertThatThrownBy(() -> hasher.hash(invalidPassword))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void returnsFalseWhenMatchesReceivesNullOrBlankArguments() {
        String hashed = hasher.hash("Password123!");

        assertThat(hasher.matches(null, hashed)).isFalse();
        assertThat(hasher.matches("   ", hashed)).isFalse();
        assertThat(hasher.matches("Password123!", null)).isFalse();
        assertThat(hasher.matches("Password123!", "   ")).isFalse();
    }
}
