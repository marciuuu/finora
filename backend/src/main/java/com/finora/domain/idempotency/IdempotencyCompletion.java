package com.finora.domain.idempotency;

public record IdempotencyCompletion(
        int statusCode,
        String bodyJson
) {

    public IdempotencyCompletion {
        if (bodyJson == null || bodyJson.isBlank()) {
            throw new IllegalArgumentException("Completion response body must not be blank.");
        }
    }
}
