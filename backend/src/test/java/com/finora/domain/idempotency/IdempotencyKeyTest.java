package com.finora.domain.idempotency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class IdempotencyKeyTest {

    @Test
    void acceptsValidUuidV4StringAndNormalizesWhitespace() {
        UUID raw = UUID.randomUUID();

        IdempotencyKey key = IdempotencyKey.parse("  " + raw + "  ");

        assertThat(key.value()).isEqualTo(raw);
    }

    @Test
    void acceptsValidUuidV4Object() {
        UUID raw = UUID.randomUUID();

        IdempotencyKey key = IdempotencyKey.of(raw);

        assertThat(key.value()).isEqualTo(raw);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
        "   ",
        "not-a-uuid",
        "12345",
        "6ba7b810-9dad-11d1-80b4-00c04fd430c8", // UUID v1
        "886313e1-3b8a-5372-9b90-0c9aee199e5d", // UUID v5
        "00000000-0000-0000-0000-000000000000", // Nil UUID (version 0)
        "12345678-1234-4123-0123-1234567890ab", // UUID v4 with non-IETF variant (0)
        "12345678-1234-4123-c123-1234567890ab"  // UUID v4 with non-IETF variant (6)
    })
    void rejectsMissingNonUuidOrNonV4Values(String invalid) {
        assertThatThrownBy(() -> IdempotencyKey.parse(invalid))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsNullOrNonV4UuidObject() {
        UUID uuidV3 = UUID.nameUUIDFromBytes("finora".getBytes());

        assertThatThrownBy(() -> IdempotencyKey.of(null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> IdempotencyKey.of(uuidV3))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void honorsEqualsHashCodeAndToStringContract() {
        UUID raw = UUID.randomUUID();
        IdempotencyKey first = IdempotencyKey.of(raw);
        IdempotencyKey second = IdempotencyKey.parse(raw.toString());
        IdempotencyKey different = IdempotencyKey.of(UUID.randomUUID());

        assertThat(first).isEqualTo(second);
        assertThat(first).hasSameHashCodeAs(second);
        assertThat(first).isNotEqualTo(different);
        assertThat(first).isNotEqualTo("not-a-key");
        assertThat(first.toString()).isEqualTo(raw.toString());
    }
}
