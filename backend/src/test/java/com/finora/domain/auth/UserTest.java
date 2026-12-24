package com.finora.domain.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class UserTest {

    private static final Instant NOW = Instant.parse("2026-04-12T15:00:00Z");
    private static final Email VALID_EMAIL = new Email("lucas@finora.app");
    private static final String VALID_HASH = "$2a$12$abcdefghijklmnopqrstuuABCDEFGHIJKLMNOPQRSTUVWXYZ01234";

    @Test
    void createsValidUserAndTrimsName() {
        UUID id = UUID.randomUUID();

        User user = new User(id, "  Lucas Silva  ", VALID_EMAIL, VALID_HASH, NOW, NOW);

        assertThat(user.id()).isEqualTo(id);
        assertThat(user.name()).isEqualTo("Lucas Silva");
        assertThat(user.email()).isEqualTo(VALID_EMAIL);
        assertThat(user.passwordHash()).isEqualTo(VALID_HASH);
        assertThat(user.createdAt()).isEqualTo(NOW);
        assertThat(user.updatedAt()).isEqualTo(NOW);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "A", "  B  "})
    void rejectsInvalidNameTooShortOrBlank(String invalidName) {
        assertThatThrownBy(() -> new User(UUID.randomUUID(), invalidName, VALID_EMAIL, VALID_HASH, NOW, NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void acceptsNameAtMinimumAndMaximumLengthBoundaries() {
        User minUser = new User(UUID.randomUUID(), "Li", VALID_EMAIL, VALID_HASH, NOW, NOW);
        User maxUser = new User(UUID.randomUUID(), "A".repeat(100), VALID_EMAIL, VALID_HASH, NOW, NOW);

        assertThat(minUser.name()).hasSize(2);
        assertThat(maxUser.name()).hasSize(100);
    }

    @Test
    void rejectsNameLongerThan100Characters() {
        String tooLong = "A".repeat(101);

        assertThatThrownBy(() -> new User(UUID.randomUUID(), tooLong, VALID_EMAIL, VALID_HASH, NOW, NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsMissingRequiredFields() {
        assertThatThrownBy(() -> new User(null, "Lucas", VALID_EMAIL, VALID_HASH, NOW, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new User(UUID.randomUUID(), "Lucas", null, VALID_HASH, NOW, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new User(UUID.randomUUID(), "Lucas", VALID_EMAIL, "   ", NOW, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new User(UUID.randomUUID(), "Lucas", VALID_EMAIL, VALID_HASH, null, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new User(UUID.randomUUID(), "Lucas", VALID_EMAIL, VALID_HASH, NOW, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void toStringRedactsPasswordHash() {
        User user = new User(UUID.randomUUID(), "Lucas Silva", VALID_EMAIL, VALID_HASH, NOW, NOW);

        String rendered = user.toString();

        assertThat(rendered).contains("[REDACTED]");
        assertThat(rendered).doesNotContain(VALID_HASH);
    }
}
