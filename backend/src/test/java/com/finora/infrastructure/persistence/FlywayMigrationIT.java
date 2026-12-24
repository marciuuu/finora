package com.finora.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatObject;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.finora.FinoraApplication;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.postgresql.util.PSQLException;
import org.postgresql.util.ServerErrorMessage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@SpringBootTest(classes = FinoraApplication.class)
class FlywayMigrationIT {

    private static final String POSTGRES_IMAGE = "postgres:16-alpine";
    private static final UUID ALIMENTACAO_CATEGORY_ID =
            UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final String SAMPLE_SHA256_HASH = "a".repeat(64);
    private static final String SAMPLE_PASSWORD_HASH =
            "$2a$12$7EqJtq98hPqEX7fNZaFWoOhi5B6c3f6fK6Q5Q6Q5Q6Q5Q6Q5Q6Q5Q";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(POSTGRES_IMAGE);

    // application.yml intentionally defines no fallback for sensitive secrets
    @DynamicPropertySource
    static void registerDatasourcePassword(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("finora.security.jwt.secret", () -> "flyway-it-jwt-secret-key-at-least-32-bytes-long!!");
    }

    @Autowired
    private JdbcClient jdbcClient;

    @AfterEach
    void cleanUpTestUsers() {
        jdbcClient.sql("DELETE FROM users").update();
    }

    @Test
    void flywayAppliesV1AndV2AndCreatesAllDomainTables() {
        List<String> appliedVersions = jdbcClient.sql("""
                        SELECT version
                        FROM flyway_schema_history
                        WHERE success = TRUE
                        ORDER BY installed_rank
                        """)
                .query(String.class)
                .list();
        assertThat(appliedVersions).containsExactly("1", "2");

        List<String> tables = jdbcClient.sql("""
                        SELECT table_name
                        FROM information_schema.tables
                        WHERE table_schema = 'public'
                          AND table_type = 'BASE TABLE'
                        """)
                .query(String.class)
                .list();
        assertThat(tables).contains(
                "users", "refresh_tokens", "categories", "transactions", "idempotency_keys");
    }

    @Test
    void transactionsColumnsMatchNumericPrecisionAndSoftDeleteMetadata() {
        ColumnPrecision amountMetadata = jdbcClient.sql("""
                        SELECT data_type, numeric_precision, numeric_scale
                        FROM information_schema.columns
                        WHERE table_schema = 'public'
                          AND table_name = 'transactions'
                          AND column_name = 'amount'
                        """)
                .query(ColumnPrecision.class)
                .single();
        assertThat(amountMetadata).isEqualTo(new ColumnPrecision("numeric", 19, 4));

        String deletedAtType = jdbcClient.sql("""
                        SELECT data_type
                        FROM information_schema.columns
                        WHERE table_schema = 'public'
                          AND table_name = 'transactions'
                          AND column_name = 'deleted_at'
                        """)
                .query(String.class)
                .single();
        assertThat(deletedAtType).isEqualTo("timestamp with time zone");
    }

    @Test
    void expectedCompositeAndPartialIndexesMatchDefinition() {
        Map<String, String> indexDefinitions = jdbcClient.sql("""
                        SELECT indexname, indexdef
                        FROM pg_indexes
                        WHERE schemaname = 'public'
                        """)
                .query(IndexDefinitionRow.class)
                .list()
                .stream()
                .collect(Collectors.toMap(IndexDefinitionRow::indexname, IndexDefinitionRow::indexdef));

        assertThat(indexDefinitions).containsKeys(
                "uq_categories_system_slug",
                "uq_categories_user_slug",
                "idx_refresh_tokens_family",
                "idx_refresh_tokens_user_active",
                "idx_tx_user_active_occurred",
                "idx_tx_user_active_category",
                "idx_tx_user_active_type_occurred",
                "idx_idempotency_expires_at");

        assertThat(indexDefinitions.get("uq_categories_system_slug"))
                .contains("CREATE UNIQUE INDEX", "ON public.categories", "(slug)", "WHERE (user_id IS NULL)");
        assertThat(indexDefinitions.get("uq_categories_user_slug"))
                .contains("CREATE UNIQUE INDEX", "ON public.categories", "(user_id, slug)", "WHERE (user_id IS NOT NULL)");
        assertThat(indexDefinitions.get("idx_refresh_tokens_family"))
                .contains("CREATE INDEX", "ON public.refresh_tokens", "(family_id)");
        assertThat(indexDefinitions.get("idx_refresh_tokens_user_active"))
                .contains("CREATE INDEX", "ON public.refresh_tokens", "(user_id)", "WHERE (revoked_at IS NULL)");
        assertThat(indexDefinitions.get("idx_tx_user_active_occurred"))
                .contains(
                        "CREATE INDEX",
                        "ON public.transactions",
                        "(user_id, occurred_at DESC, created_at DESC)",
                        "WHERE (deleted_at IS NULL)");
        assertThat(indexDefinitions.get("idx_tx_user_active_category"))
                .contains(
                        "CREATE INDEX",
                        "ON public.transactions",
                        "(user_id, category_id, occurred_at DESC)",
                        "WHERE (deleted_at IS NULL)");
        assertThat(indexDefinitions.get("idx_tx_user_active_type_occurred"))
                .contains(
                        "CREATE INDEX",
                        "ON public.transactions",
                        "(user_id, type, occurred_at DESC)",
                        "WHERE (deleted_at IS NULL)");
        assertThat(indexDefinitions.get("idx_idempotency_expires_at"))
                .contains("CREATE INDEX", "ON public.idempotency_keys", "(expires_at)");
    }

    @Test
    void v2SeedsAllEightSystemCategoriesWithExpectedMetadata() {
        List<CategorySeedRow> seededCategories = jdbcClient.sql("""
                        SELECT id, user_id, name, slug, type, icon_key, is_system
                        FROM categories
                        WHERE is_system = TRUE
                        ORDER BY id
                        """)
                .query(CategorySeedRow.class)
                .list();

        assertThat(seededCategories).containsExactly(
                new CategorySeedRow(UUID.fromString("10000000-0000-4000-8000-000000000001"),
                        null, "Alimentação", "alimentacao", "EXPENSE", "utensils", true),
                new CategorySeedRow(UUID.fromString("10000000-0000-4000-8000-000000000002"),
                        null, "Transporte", "transporte", "EXPENSE", "car", true),
                new CategorySeedRow(UUID.fromString("10000000-0000-4000-8000-000000000003"),
                        null, "Moradia", "moradia", "EXPENSE", "home", true),
                new CategorySeedRow(UUID.fromString("10000000-0000-4000-8000-000000000004"),
                        null, "Saúde", "saude", "EXPENSE", "heart-pulse", true),
                new CategorySeedRow(UUID.fromString("10000000-0000-4000-8000-000000000005"),
                        null, "Lazer", "lazer", "EXPENSE", "film", true),
                new CategorySeedRow(UUID.fromString("10000000-0000-4000-8000-000000000006"),
                        null, "Educação", "educacao", "EXPENSE", "book-open", true),
                new CategorySeedRow(UUID.fromString("10000000-0000-4000-8000-000000000007"),
                        null, "Salário/Renda", "salario-renda", "INCOME", "wallet", true),
                new CategorySeedRow(UUID.fromString("10000000-0000-4000-8000-000000000008"),
                        null, "Outros", "outros", "BOTH", "tag", true));
    }

    @Test
    void v2SeedIsIdempotentWhenReexecuted() throws IOException {
        String v2Sql = new ClassPathResource("db/migration/V2__seed_system_categories.sql")
                .getContentAsString(StandardCharsets.UTF_8);

        int insertedOnReplay = jdbcClient.sql(v2Sql).update();

        assertThat(insertedOnReplay).isZero();
        int systemCategoryCount = jdbcClient.sql("SELECT count(*) FROM categories WHERE is_system = TRUE")
                .query(Integer.class)
                .single();
        assertThat(systemCategoryCount).isEqualTo(8);
    }

    @Test
    void usersTableEnforcesUniqueEmailConstraint() {
        insertUser(UUID.randomUUID(), "alice@finora.app");

        assertConstraintViolation(
                () -> insertUser(UUID.randomUUID(), "alice@finora.app"),
                "uq_users_email");
    }

    @Test
    void categoriesTableEnforcesCheckAndPartialUniqueSlugConstraints() {
        UUID firstUserId = insertUser(UUID.randomUUID(), "cat-owner-1@finora.app");
        UUID secondUserId = insertUser(UUID.randomUUID(), "cat-owner-2@finora.app");

        assertConstraintViolation(
                () -> insertCategory(
                        new CategoryInsert(UUID.randomUUID(), firstUserId, "Invalid", "invalid-type", "TRANSFER", false)),
                "chk_categories_type");
        assertConstraintViolation(
                () -> insertCategory(
                        new CategoryInsert(UUID.randomUUID(), firstUserId, "Bad System", "bad-sys", "EXPENSE", true)),
                "chk_categories_system_owner");
        assertConstraintViolation(
                () -> insertCategory(
                        new CategoryInsert(UUID.randomUUID(), null, "Orphan Custom", "orphan-custom", "EXPENSE", false)),
                "chk_categories_system_owner");
        assertConstraintViolation(
                () -> insertCategory(
                        new CategoryInsert(UUID.randomUUID(), null, "Dup System", "alimentacao", "EXPENSE", true)),
                "uq_categories_system_slug");

        insertCategory(new CategoryInsert(UUID.randomUUID(), firstUserId, "Pets", "pets", "EXPENSE", false));
        insertCategory(new CategoryInsert(UUID.randomUUID(), secondUserId, "Pets", "pets", "EXPENSE", false));

        assertConstraintViolation(
                () -> insertCategory(
                        new CategoryInsert(UUID.randomUUID(), firstUserId, "Pets 2", "pets", "EXPENSE", false)),
                "uq_categories_user_slug");
    }

    @Test
    void transactionsTableEnforcesAmountTypeAndCurrencyCheckConstraints() {
        UUID userId = insertUser(UUID.randomUUID(), "tx-check@finora.app");

        assertConstraintViolation(
                () -> insertTransaction(new TransactionInsert(
                        UUID.randomUUID(), userId, ALIMENTACAO_CATEGORY_ID, "EXPENSE", BigDecimal.ZERO, "BRL")),
                "chk_transactions_amount_positive");
        assertConstraintViolation(
                () -> insertTransaction(new TransactionInsert(
                        UUID.randomUUID(), userId, ALIMENTACAO_CATEGORY_ID, "EXPENSE", new BigDecimal("-0.0001"), "BRL")),
                "chk_transactions_amount_positive");
        assertConstraintViolation(
                () -> insertTransaction(new TransactionInsert(
                        UUID.randomUUID(), userId, ALIMENTACAO_CATEGORY_ID, "EXPENSE", new BigDecimal("-5.00"), "BRL")),
                "chk_transactions_amount_positive");
        assertConstraintViolation(
                () -> insertTransaction(new TransactionInsert(
                        UUID.randomUUID(), userId, ALIMENTACAO_CATEGORY_ID, "BOTH", new BigDecimal("10.00"), "BRL")),
                "chk_transactions_type");
        assertConstraintViolation(
                () -> insertTransaction(new TransactionInsert(
                        UUID.randomUUID(), userId, ALIMENTACAO_CATEGORY_ID, "EXPENSE", new BigDecimal("10.00"), "USD")),
                "chk_transactions_currency");

        UUID smallestPositiveTxId = UUID.randomUUID();
        insertTransaction(new TransactionInsert(
                smallestPositiveTxId, userId, ALIMENTACAO_CATEGORY_ID, "EXPENSE", new BigDecimal("0.0001"), "BRL"));
        BigDecimal smallestPersisted = jdbcClient.sql("SELECT amount FROM transactions WHERE id = :id")
                .param("id", smallestPositiveTxId)
                .query(BigDecimal.class)
                .single();
        assertThat(smallestPersisted).isEqualByComparingTo("0.0001");
    }

    @Test
    void transactionsTablePreservesNumericPrecisionSoftDeleteAndCategoryRestrict() {
        UUID userId = insertUser(UUID.randomUUID(), "tx-valid@finora.app");
        UUID customCategoryId = UUID.randomUUID();
        insertCategory(new CategoryInsert(customCategoryId, userId, "Viagem", "viagem", "EXPENSE", false));

        UUID transactionId = UUID.randomUUID();
        insertTransaction(new TransactionInsert(
                transactionId, userId, customCategoryId, "EXPENSE", new BigDecimal("12345.6789"), "BRL"));

        BigDecimal persistedAmount = jdbcClient.sql("SELECT amount FROM transactions WHERE id = :id")
                .param("id", transactionId)
                .query(BigDecimal.class)
                .single();
        assertThat(persistedAmount).isEqualByComparingTo("12345.6789");
        assertThat(persistedAmount.scale()).isEqualTo(4);

        OffsetDateTime deletedAtBefore = jdbcClient.sql("SELECT deleted_at FROM transactions WHERE id = :id")
                .param("id", transactionId)
                .query(OffsetDateTime.class)
                .optional()
                .orElse(null);
        assertThat(deletedAtBefore).isNull();

        jdbcClient.sql("UPDATE transactions SET deleted_at = now() WHERE id = :id")
                .param("id", transactionId)
                .update();

        OffsetDateTime deletedAtAfter = jdbcClient.sql("SELECT deleted_at FROM transactions WHERE id = :id")
                .param("id", transactionId)
                .query(OffsetDateTime.class)
                .single();
        assertThat(deletedAtAfter).isNotNull();

        assertConstraintViolation(
                () -> jdbcClient.sql("DELETE FROM categories WHERE id = :id")
                        .param("id", customCategoryId)
                        .update(),
                "fk_transactions_category");
    }

    @Test
    void idempotencyKeysTableEnforcesUniqueUserKeyStatusCheckAndJsonbResponse() {
        UUID firstUserId = insertUser(UUID.randomUUID(), "idem-user-1@finora.app");
        UUID secondUserId = insertUser(UUID.randomUUID(), "idem-user-2@finora.app");
        UUID sharedKey = UUID.randomUUID();

        insertIdempotencyKey(firstUserId, sharedKey, "IN_PROGRESS", null, null);
        insertIdempotencyKey(secondUserId, sharedKey, "COMPLETED", (short) 201, "{\"id\":\"tx-1\"}");

        assertConstraintViolation(
                () -> insertIdempotencyKey(firstUserId, sharedKey, "COMPLETED", (short) 201, "{\"id\":\"tx-2\"}"),
                "uq_idempotency_user_key");

        assertConstraintViolation(
                () -> insertIdempotencyKey(firstUserId, UUID.randomUUID(), "FAILED", null, null),
                "chk_idempotency_status");

        IdempotencyResponseRow persisted = jdbcClient.sql("""
                        SELECT response_status, response_body::text AS response_body
                        FROM idempotency_keys
                        WHERE user_id = :userId AND idempotency_key = :key
                        """)
                .param("userId", secondUserId)
                .param("key", sharedKey)
                .query(IdempotencyResponseRow.class)
                .single();
        assertThat(persisted.responseStatus()).isEqualTo((short) 201);
        assertThat(persisted.responseBody()).contains("\"id\"", "\"tx-1\"");
    }

    @Test
    void refreshTokensTableEnforcesUniqueHashAndSetNullOnReplacement() {
        UUID userId = insertUser(UUID.randomUUID(), "rt-user@finora.app");
        UUID familyId = UUID.randomUUID();
        UUID replacementTokenId = UUID.randomUUID();
        UUID originalTokenId = UUID.randomUUID();

        insertRefreshToken(new RefreshTokenInsert(replacementTokenId, userId, familyId, "b".repeat(64), null));
        insertRefreshToken(new RefreshTokenInsert(
                originalTokenId, userId, familyId, "c".repeat(64), replacementTokenId));

        assertConstraintViolation(
                () -> insertRefreshToken(
                        new RefreshTokenInsert(UUID.randomUUID(), userId, familyId, "b".repeat(64), null)),
                "uq_refresh_tokens_token_hash");

        jdbcClient.sql("DELETE FROM refresh_tokens WHERE id = :id")
                .param("id", replacementTokenId)
                .update();

        UUID replacedByAfterDelete = jdbcClient.sql(
                        "SELECT replaced_by_token_id FROM refresh_tokens WHERE id = :id")
                .param("id", originalTokenId)
                .query(UUID.class)
                .optional()
                .orElse(null);
        assertThat(replacedByAfterDelete).isNull();
    }

    @Test
    void deletingUserCascadesOwnedRecordsAndPreservesSystemCategories() {
        UUID userId = insertUser(UUID.randomUUID(), "cascade-user@finora.app");
        UUID customCategoryId = UUID.randomUUID();
        insertCategory(new CategoryInsert(customCategoryId, userId, "Assinaturas", "assinaturas", "EXPENSE", false));
        insertRefreshToken(new RefreshTokenInsert(
                UUID.randomUUID(), userId, UUID.randomUUID(), "d".repeat(64), null));
        insertTransaction(new TransactionInsert(
                UUID.randomUUID(), userId, ALIMENTACAO_CATEGORY_ID, "EXPENSE", new BigDecimal("25.50"), "BRL"));
        insertIdempotencyKey(userId, UUID.randomUUID(), "COMPLETED", (short) 201, "{\"ok\":true}");

        jdbcClient.sql("DELETE FROM users WHERE id = :id").param("id", userId).update();

        assertThat(countRowsForUser("categories", userId)).isZero();
        assertThat(countRowsForUser("refresh_tokens", userId)).isZero();
        assertThat(countRowsForUser("transactions", userId)).isZero();
        assertThat(countRowsForUser("idempotency_keys", userId)).isZero();

        int systemCategoryCount = jdbcClient.sql("SELECT count(*) FROM categories WHERE is_system = TRUE")
                .query(Integer.class)
                .single();
        assertThat(systemCategoryCount).isEqualTo(8);
    }

    private void assertConstraintViolation(ThrowingCallable action, String expectedConstraintName) {
        assertThatThrownBy(action)
                .isInstanceOf(DataIntegrityViolationException.class)
                .satisfies(ex -> {
                    PSQLException psqlException = findCause(ex, PSQLException.class);
                    assertThatObject(psqlException)
                            .as("Expected PSQLException cause for constraint '%s'", expectedConstraintName)
                            .isNotNull();
                    ServerErrorMessage serverError = psqlException.getServerErrorMessage();
                    assertThat(serverError)
                            .as("Expected PostgreSQL ServerErrorMessage for constraint '%s'", expectedConstraintName)
                            .isNotNull();
                    assertThat(serverError.getConstraint()).isEqualTo(expectedConstraintName);
                });
    }

    private <T extends Throwable> T findCause(Throwable throwable, Class<T> type) {
        Throwable current = throwable;
        while (current != null) {
            if (type.isInstance(current)) {
                return type.cast(current);
            }
            current = current.getCause();
        }
        return null;
    }

    private int countRowsForUser(String tableName, UUID userId) {
        String sql = switch (tableName) {
            case "categories" -> "SELECT count(*) FROM categories WHERE user_id = :userId";
            case "refresh_tokens" -> "SELECT count(*) FROM refresh_tokens WHERE user_id = :userId";
            case "transactions" -> "SELECT count(*) FROM transactions WHERE user_id = :userId";
            case "idempotency_keys" -> "SELECT count(*) FROM idempotency_keys WHERE user_id = :userId";
            default -> throw new IllegalArgumentException("Unsupported table: " + tableName);
        };
        return jdbcClient.sql(sql).param("userId", userId).query(Integer.class).single();
    }

    private UUID insertUser(UUID id, String email) {
        jdbcClient.sql("""
                        INSERT INTO users (id, name, email, password_hash)
                        VALUES (:id, :name, :email, :passwordHash)
                        """)
                .param("id", id)
                .param("name", "Usuario Teste")
                .param("email", email)
                .param("passwordHash", SAMPLE_PASSWORD_HASH)
                .update();
        return id;
    }

    private void insertCategory(CategoryInsert data) {
        jdbcClient.sql("""
                        INSERT INTO categories (id, user_id, name, slug, type, icon_key, is_system)
                        VALUES (:id, :userId, :name, :slug, :type, 'tag', :isSystem)
                        """)
                .param("id", data.id())
                .param("userId", data.userId())
                .param("name", data.name())
                .param("slug", data.slug())
                .param("type", data.type())
                .param("isSystem", data.isSystem())
                .update();
    }

    private void insertTransaction(TransactionInsert data) {
        jdbcClient.sql("""
                        INSERT INTO transactions (id, user_id, category_id, type, amount, currency, occurred_at)
                        VALUES (:id, :userId, :categoryId, :type, :amount, :currency, :occurredAt)
                        """)
                .param("id", data.id())
                .param("userId", data.userId())
                .param("categoryId", data.categoryId())
                .param("type", data.type())
                .param("amount", data.amount())
                .param("currency", data.currency())
                .param("occurredAt", LocalDate.of(2026, 4, 12))
                .update();
    }

    private void insertIdempotencyKey(
            UUID userId, UUID idempotencyKey, String status, Short responseStatus, String responseBody) {
        jdbcClient.sql("""
                        INSERT INTO idempotency_keys
                            (id, user_id, idempotency_key, request_hash, status, response_status, response_body, expires_at)
                        VALUES
                            (:id, :userId, :idempotencyKey, :requestHash, :status, :responseStatus, CAST(:responseBody AS jsonb), :expiresAt)
                        """)
                .param("id", UUID.randomUUID())
                .param("userId", userId)
                .param("idempotencyKey", idempotencyKey)
                .param("requestHash", SAMPLE_SHA256_HASH)
                .param("status", status)
                .param("responseStatus", responseStatus)
                .param("responseBody", responseBody)
                .param("expiresAt", OffsetDateTime.now(ZoneOffset.UTC).plusHours(24))
                .update();
    }

    private void insertRefreshToken(RefreshTokenInsert data) {
        jdbcClient.sql("""
                        INSERT INTO refresh_tokens
                            (id, user_id, family_id, token_hash, expires_at, replaced_by_token_id)
                        VALUES
                            (:id, :userId, :familyId, :tokenHash, :expiresAt, :replacedByTokenId)
                        """)
                .param("id", data.id())
                .param("userId", data.userId())
                .param("familyId", data.familyId())
                .param("tokenHash", data.tokenHash())
                .param("expiresAt", OffsetDateTime.now(ZoneOffset.UTC).plusDays(7))
                .param("replacedByTokenId", data.replacedByTokenId())
                .update();
    }

    private record ColumnPrecision(String dataType, int numericPrecision, int numericScale) {
    }

    private record IndexDefinitionRow(String indexname, String indexdef) {
    }

    private record IdempotencyResponseRow(Short responseStatus, String responseBody) {
    }

    private record CategorySeedRow(
            UUID id,
            UUID userId,
            String name,
            String slug,
            String type,
            String iconKey,
            boolean isSystem) {
    }

    private record CategoryInsert(
            UUID id, UUID userId, String name, String slug, String type, boolean isSystem) {
    }

    private record TransactionInsert(
            UUID id,
            UUID userId,
            UUID categoryId,
            String type,
            BigDecimal amount,
            String currency) {
    }

    private record RefreshTokenInsert(
            UUID id,
            UUID userId,
            UUID familyId,
            String tokenHash,
            UUID replacedByTokenId) {
    }
}
