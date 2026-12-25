package com.finora.domain.finance;

import java.time.Instant;
import java.util.UUID;

public record Transaction(
        UUID id,
        UUID userId,
        UUID categoryId,
        TransactionType type,
        Money money,
        TransactionDate occurredAt,
        String description,
        Instant createdAt,
        Instant updatedAt,
        Instant deletedAt
) {

    public static final int MAX_DESCRIPTION_LENGTH = 200;

    public Transaction {
        if (id == null) {
            throw new IllegalArgumentException("Transaction id must not be null.");
        }
        if (userId == null) {
            throw new IllegalArgumentException("Transaction userId must not be null.");
        }
        if (categoryId == null) {
            throw new IllegalArgumentException("Selecione uma categoria.");
        }
        if (type == null) {
            throw new IllegalArgumentException("Transaction type must not be null.");
        }
        if (money == null) {
            throw new IllegalArgumentException("Informe um valor maior que zero.");
        }
        if (occurredAt == null) {
            throw new IllegalArgumentException("Verifique a data informada.");
        }
        if (createdAt == null || updatedAt == null) {
            throw new IllegalArgumentException("Transaction audit timestamps must not be null.");
        }
        description = normalizeDescription(description);
    }

    public static Transaction create(TransactionDraft draft, Instant now) {
        if (draft == null) {
            throw new IllegalArgumentException("Transaction draft must not be null.");
        }
        if (draft.category() == null) {
            throw new IllegalArgumentException("Selecione uma categoria.");
        }
        if (!draft.category().isCompatibleWith(draft.type())) {
            throw new IncompatibleCategoryTypeException(
                    "Categoria incompatível com o tipo de transação informado."
            );
        }
        return new Transaction(
                draft.id(),
                draft.userId(),
                draft.category().id(),
                draft.type(),
                draft.money(),
                draft.occurredAt(),
                draft.description(),
                now,
                now,
                null
        );
    }

    public boolean isActive() {
        return deletedAt == null;
    }

    public Transaction update(TransactionDraft updatedDraft, Instant now) {
        if (updatedDraft == null) {
            throw new IllegalArgumentException("Transaction draft must not be null.");
        }
        ensureMutableBy(updatedDraft.userId());
        if (updatedDraft.category() == null) {
            throw new IllegalArgumentException("Selecione uma categoria.");
        }
        if (!updatedDraft.category().isCompatibleWith(updatedDraft.type())) {
            throw new IncompatibleCategoryTypeException(
                    "Categoria incompatível com o tipo de transação informado."
            );
        }
        return new Transaction(
                this.id,
                this.userId,
                updatedDraft.category().id(),
                updatedDraft.type(),
                updatedDraft.money(),
                updatedDraft.occurredAt(),
                updatedDraft.description(),
                this.createdAt,
                now,
                null
        );
    }

    public Transaction softDelete(UUID actorUserId, Instant deletedAtInstant) {
        ensureMutableBy(actorUserId);
        if (deletedAtInstant == null) {
            throw new IllegalArgumentException("Deletion timestamp must not be null.");
        }
        return new Transaction(
                this.id,
                this.userId,
                this.categoryId,
                this.type,
                this.money,
                this.occurredAt,
                this.description,
                this.createdAt,
                deletedAtInstant,
                deletedAtInstant
        );
    }

    private void ensureMutableBy(UUID actorUserId) {
        if (!isActive()) {
            throw new IllegalStateException("Deleted transaction cannot be modified.");
        }
        if (actorUserId == null || !this.userId.equals(actorUserId)) {
            throw new IllegalStateException("Transaction can only be modified by its owner.");
        }
    }

    private static String normalizeDescription(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.length() > MAX_DESCRIPTION_LENGTH) {
            throw new IllegalArgumentException("A descrição deve ter no máximo 200 caracteres.");
        }
        return trimmed;
    }
}
