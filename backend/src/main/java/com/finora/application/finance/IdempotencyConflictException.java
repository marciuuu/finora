package com.finora.application.finance;

public class IdempotencyConflictException extends RuntimeException {

    public static final String CODE_IN_PROGRESS = "IDEMPOTENCY_IN_PROGRESS";
    public static final String CODE_DIFFERENT_PAYLOAD = "IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_PAYLOAD";

    private final String code;
    private final String typeSlug;
    private final String title;

    private IdempotencyConflictException(String code, String typeSlug, String title, String detail) {
        super(detail);
        this.code = code;
        this.typeSlug = typeSlug;
        this.title = title;
    }

    public static IdempotencyConflictException inProgress() {
        return new IdempotencyConflictException(
                CODE_IN_PROGRESS,
                "idempotency-in-progress",
                "Requisição em andamento",
                "Uma requisição com esta Idempotency-Key já está em processamento."
        );
    }

    public static IdempotencyConflictException differentPayload() {
        return new IdempotencyConflictException(
                CODE_DIFFERENT_PAYLOAD,
                "idempotency-key-reused",
                "Conflito de idempotência",
                "Esta Idempotency-Key já foi utilizada com dados diferentes."
        );
    }

    public String code() {
        return code;
    }

    public String typeSlug() {
        return typeSlug;
    }

    public String title() {
        return title;
    }
}
