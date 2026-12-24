-- Finora MVP initial relational schema (3FN, PostgreSQL 16)
-- Zero JPA/Hibernate; explicit constraints, ON DELETE policies, and query-oriented indexes.

CREATE TABLE users (
    id            UUID         PRIMARY KEY,
    name          VARCHAR(100) NOT NULL,
    email         VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT uq_users_email UNIQUE (email)
);

CREATE TABLE refresh_tokens (
    id                   UUID        PRIMARY KEY,
    user_id              UUID        NOT NULL,
    family_id            UUID        NOT NULL,
    token_hash           CHAR(64)    NOT NULL,
    expires_at           TIMESTAMPTZ NOT NULL,
    revoked_at           TIMESTAMPTZ NULL,
    replaced_by_token_id UUID        NULL,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT uq_refresh_tokens_token_hash UNIQUE (token_hash),
    CONSTRAINT fk_refresh_tokens_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_refresh_tokens_replaced_by
        FOREIGN KEY (replaced_by_token_id) REFERENCES refresh_tokens (id) ON DELETE SET NULL
);

CREATE INDEX idx_refresh_tokens_family
    ON refresh_tokens (family_id);

CREATE INDEX idx_refresh_tokens_user_active
    ON refresh_tokens (user_id)
    WHERE revoked_at IS NULL;

CREATE TABLE categories (
    id         UUID        PRIMARY KEY,
    user_id    UUID        NULL,
    name       VARCHAR(60) NOT NULL,
    slug       VARCHAR(60) NOT NULL,
    type       VARCHAR(20) NOT NULL,
    icon_key   VARCHAR(40) NOT NULL,
    is_system  BOOLEAN     NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT fk_categories_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT chk_categories_type
        CHECK (type IN ('EXPENSE', 'INCOME', 'BOTH')),
    CONSTRAINT chk_categories_system_owner
        CHECK ((is_system = TRUE AND user_id IS NULL) OR (is_system = FALSE AND user_id IS NOT NULL))
);

CREATE UNIQUE INDEX uq_categories_system_slug
    ON categories (slug)
    WHERE user_id IS NULL;

CREATE UNIQUE INDEX uq_categories_user_slug
    ON categories (user_id, slug)
    WHERE user_id IS NOT NULL;

CREATE TABLE transactions (
    id          UUID           PRIMARY KEY,
    user_id     UUID           NOT NULL,
    category_id UUID           NOT NULL,
    type        VARCHAR(20)    NOT NULL,
    amount      NUMERIC(19, 4) NOT NULL,
    currency    CHAR(3)        NOT NULL DEFAULT 'BRL',
    occurred_at DATE           NOT NULL,
    description VARCHAR(200)   NULL,
    created_at  TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ    NOT NULL DEFAULT now(),
    deleted_at  TIMESTAMPTZ    NULL,

    CONSTRAINT fk_transactions_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_transactions_category
        FOREIGN KEY (category_id) REFERENCES categories (id) ON DELETE RESTRICT,
    CONSTRAINT chk_transactions_type
        CHECK (type IN ('EXPENSE', 'INCOME')),
    CONSTRAINT chk_transactions_amount_positive
        CHECK (amount > 0),
    CONSTRAINT chk_transactions_currency
        CHECK (currency = 'BRL')
);

CREATE INDEX idx_tx_user_active_occurred
    ON transactions (user_id, occurred_at DESC, created_at DESC)
    WHERE deleted_at IS NULL;

CREATE INDEX idx_tx_user_active_category
    ON transactions (user_id, category_id, occurred_at DESC)
    WHERE deleted_at IS NULL;

CREATE INDEX idx_tx_user_active_type_occurred
    ON transactions (user_id, type, occurred_at DESC)
    WHERE deleted_at IS NULL;

CREATE TABLE idempotency_keys (
    id              UUID        PRIMARY KEY,
    user_id         UUID        NOT NULL,
    idempotency_key UUID        NOT NULL,
    request_hash    CHAR(64)    NOT NULL,
    status          VARCHAR(20) NOT NULL,
    response_status SMALLINT    NULL,
    response_body   JSONB       NULL,
    expires_at      TIMESTAMPTZ NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT fk_idempotency_keys_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT uq_idempotency_user_key
        UNIQUE (user_id, idempotency_key),
    CONSTRAINT chk_idempotency_status
        CHECK (status IN ('IN_PROGRESS', 'COMPLETED'))
);

CREATE INDEX idx_idempotency_expires_at
    ON idempotency_keys (expires_at);
