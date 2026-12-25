package com.finora.application.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class OpaqueTokenServiceTest {

    private final OpaqueTokenService service = new OpaqueTokenService();

    @Test
    void generatesUniqueUrlSafeRawTokensWithoutPadding() {
        String first = service.generateRawToken();
        String second = service.generateRawToken();

        assertThat(first)
                .hasSize(43)
                .matches("^[A-Za-z0-9_-]{43}$");
        assertThat(second)
                .hasSize(43)
                .matches("^[A-Za-z0-9_-]{43}$")
                .isNotEqualTo(first);
    }

    @Test
    void hashesRawTokenDeterministicallyAs64CharLowercaseSha256Hex() {
        String raw = "sample-opaque-refresh-token";

        String hash1 = service.hash(raw);
        String hash2 = service.hash(raw);

        assertThat(hash1)
                .hasSize(64)
                .matches("^[0-9a-f]{64}$")
                .isEqualTo(hash2)
                .isNotEqualTo(raw);
    }

    @Test
    void rejectsNullOrBlankRawTokenOnHash() {
        assertThatThrownBy(() -> service.hash(null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.hash("   "))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
