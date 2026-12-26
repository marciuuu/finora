package com.finora.domain.idempotency;

import java.util.Objects;
import java.util.UUID;

public final class IdempotencyKey {

    private static final int UUID_V4_VERSION = 4;
    private static final int IETF_VARIANT = 2;

    private final UUID value;

    private IdempotencyKey(UUID value) {
        this.value = value;
    }

    public static IdempotencyKey parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Cabeçalho Idempotency-Key obrigatório. Informe um UUID v4 válido.");
        }
        try {
            return of(UUID.fromString(raw.trim()));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Cabeçalho Idempotency-Key inválido. Informe um UUID v4 válido.", ex);
        }
    }

    public static IdempotencyKey of(UUID uuid) {
        if (uuid == null || uuid.version() != UUID_V4_VERSION || uuid.variant() != IETF_VARIANT) {
            throw new IllegalArgumentException("Cabeçalho Idempotency-Key inválido. Informe um UUID v4 válido.");
        }
        return new IdempotencyKey(uuid);
    }

    public UUID value() {
        return value;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof IdempotencyKey that)) {
            return false;
        }
        return value.equals(that.value);
    }

    @Override
    public int hashCode() {
        return Objects.hash(value);
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
