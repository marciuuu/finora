package com.finora.infrastructure.web.finance;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.finora.application.finance.FieldPatch;

public final class UpdateTransactionRequest {

    private FieldPatch<String> type = FieldPatch.absent();
    private FieldPatch<String> amount = FieldPatch.absent();
    private FieldPatch<String> categoryId = FieldPatch.absent();
    private FieldPatch<String> occurredAt = FieldPatch.absent();
    private FieldPatch<String> description = FieldPatch.absent();

    @JsonSetter("type")
    public void setType(String type) {
        this.type = FieldPatch.of(type);
    }

    @JsonSetter("amount")
    public void setAmount(String amount) {
        this.amount = FieldPatch.of(amount);
    }

    @JsonSetter("categoryId")
    public void setCategoryId(String categoryId) {
        this.categoryId = FieldPatch.of(categoryId);
    }

    @JsonSetter("occurredAt")
    public void setOccurredAt(String occurredAt) {
        this.occurredAt = FieldPatch.of(occurredAt);
    }

    @JsonSetter("description")
    public void setDescription(String description) {
        this.description = FieldPatch.of(description);
    }

    public FieldPatch<String> type() {
        return type;
    }

    public FieldPatch<String> amount() {
        return amount;
    }

    public FieldPatch<String> categoryId() {
        return categoryId;
    }

    public FieldPatch<String> occurredAt() {
        return occurredAt;
    }

    public FieldPatch<String> description() {
        return description;
    }
}
