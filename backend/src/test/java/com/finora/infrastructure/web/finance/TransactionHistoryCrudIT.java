package com.finora.infrastructure.web.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.finora.FinoraApplication;
import com.finora.domain.finance.Category;
import com.finora.domain.finance.CategoryRepository;
import com.finora.domain.finance.Money;
import com.finora.domain.finance.Transaction;
import com.finora.domain.finance.TransactionDraft;
import com.finora.domain.finance.TransactionRepository;
import com.finora.infrastructure.security.RateLimitFilter;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionOperations;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@SpringBootTest(classes = FinoraApplication.class)
@AutoConfigureMockMvc
class TransactionHistoryCrudIT {

    private static final String POSTGRES_IMAGE = "postgres:16-alpine";
    private static final UUID FOOD_CATEGORY_ID = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID TRANSPORT_CATEGORY_ID = UUID.fromString("10000000-0000-4000-8000-000000000002");
    private static final UUID SALARY_CATEGORY_ID = UUID.fromString("10000000-0000-4000-8000-000000000007");

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(POSTGRES_IMAGE);

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("finora.security.jwt.secret", () -> "it-tx-history-crud-jwt-secret-key-at-least-32-bytes!");
        registry.add("finora.security.rate-limit.transaction-mutations-per-minute", () -> "100");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RateLimitFilter rateLimitFilter;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private TransactionOperations transactionOperations;

    @BeforeEach
    void setUp() {
        rateLimitFilter.resetBuckets();
    }

    @AfterEach
    void cleanUp() {
        jdbcClient.sql("DELETE FROM transactions").update();
        jdbcClient.sql("DELETE FROM idempotency_keys").update();
        jdbcClient.sql("DELETE FROM categories WHERE is_system = FALSE").update();
        jdbcClient.sql("DELETE FROM users").update();
    }

    @Test
    void rejectsUnauthenticatedRequestsToListGetPatchAndDeleteWith401() throws Exception {
        UUID randomId = UUID.randomUUID();
        mockMvc.perform(get("/api/v1/transactions"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/transactions/{id}", randomId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/v1/transactions/{id}", randomId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":\"10.00\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/v1/transactions/{id}", randomId))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void enforcesAntiIdorReturning404ForUserBAndIsolatingListResults() throws Exception {
        AuthSession userA = registerUser("ca03.usera@finora.app");
        AuthSession userB = registerUser("ca03.userb@finora.app");

        UUID txA = createTransaction(userA, "EXPENSE", "45.90", FOOD_CATEGORY_ID, "2026-04-10", "Almoço A");
        UUID txB = createTransaction(userB, "EXPENSE", "19.90", TRANSPORT_CATEGORY_ID, "2026-04-11", "Ônibus B");

        // User B cannot GET User A's transaction
        mockMvc.perform(get("/api/v1/transactions/{id}", txA)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userB.accessToken()))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));

        // User B cannot PATCH User A's transaction
        mockMvc.perform(patch("/api/v1/transactions/{id}", txA)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userB.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":\"999.99\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));

        // User B cannot DELETE User A's transaction
        mockMvc.perform(delete("/api/v1/transactions/{id}", txA)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userB.accessToken()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));

        // User A's transaction remains untouched and active
        BigDecimal storedAmount = jdbcClient.sql("SELECT amount FROM transactions WHERE id = :id AND deleted_at IS NULL")
                .param("id", txA)
                .query(BigDecimal.class)
                .single();
        assertThat(storedAmount).isEqualByComparingTo("45.9000");

        // User B's listing contains ONLY User B's transaction
        mockMvc.perform(get("/api/v1/transactions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userB.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(txB.toString()));
    }

    @Test
    void softDeletesTransactionSettingDeletedAtHidingFromReadsAndReturning404OnSecondDelete() throws Exception {
        AuthSession user = registerUser("ca05.softdelete@finora.app");
        UUID txId = createTransaction(user, "EXPENSE", "60.00", FOOD_CATEGORY_ID, "2026-04-12", "Mercado");

        mockMvc.perform(delete("/api/v1/transactions/{id}", txId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.accessToken()))
                .andExpect(status().isNoContent());

        // Row remains in PostgreSQL with deleted_at IS NOT NULL
        OffsetDateTime deletedAt = jdbcClient.sql("SELECT deleted_at FROM transactions WHERE id = :id")
                .param("id", txId)
                .query(OffsetDateTime.class)
                .single();
        assertThat(deletedAt).isNotNull();

        // Hidden from GET list and GET by id
        mockMvc.perform(get("/api/v1/transactions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.items").isEmpty());

        mockMvc.perform(get("/api/v1/transactions/{id}", txId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.accessToken()))
                .andExpect(status().isNotFound());

        mockMvc.perform(patch("/api/v1/transactions/{id}", txId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":\"70.00\"}"))
                .andExpect(status().isNotFound());

        // Second DELETE returns 404
        mockMvc.perform(delete("/api/v1/transactions/{id}", txId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.accessToken()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void listsTransactionsOrderedByOccurredAtDescCreatedAtDescWithFiltersAndPagination() throws Exception {
        AuthSession user = registerUser("rf08.filters@finora.app");

        UUID olderDateTx = insertDirectTransaction(
                user.userId(), FOOD_CATEGORY_ID, "EXPENSE", "20.00",
                LocalDate.of(2026, 4, 1), "Primeiro", OffsetDateTime.parse("2026-04-01T10:00:00Z")
        );
        UUID sameDateEarlierCreated = insertDirectTransaction(
                user.userId(), FOOD_CATEGORY_ID, "EXPENSE", "30.00",
                LocalDate.of(2026, 4, 10), "Manhã", OffsetDateTime.parse("2026-04-10T09:00:00Z")
        );
        UUID sameDateLaterCreated = insertDirectTransaction(
                user.userId(), TRANSPORT_CATEGORY_ID, "EXPENSE", "15.00",
                LocalDate.of(2026, 4, 10), "Tarde", OffsetDateTime.parse("2026-04-10T18:00:00Z")
        );
        UUID incomeTx = insertDirectTransaction(
                user.userId(), SALARY_CATEGORY_ID, "INCOME", "3500.00",
                LocalDate.of(2026, 4, 12), "Salário", OffsetDateTime.parse("2026-04-12T08:00:00Z")
        );

        // Full ordered page (size=2, page=0 -> incomeTx, sameDateLaterCreated)
        mockMvc.perform(get("/api/v1/transactions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.accessToken())
                        .param("page", "0")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.items[0].id").value(incomeTx.toString()))
                .andExpect(jsonPath("$.items[1].id").value(sameDateLaterCreated.toString()));

        // Second page (page=1, size=2 -> sameDateEarlierCreated, olderDateTx)
        mockMvc.perform(get("/api/v1/transactions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.accessToken())
                        .param("page", "1")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(sameDateEarlierCreated.toString()))
                .andExpect(jsonPath("$.items[1].id").value(olderDateTx.toString()));

        // Combined filters: from/to + categoryId + type
        mockMvc.perform(get("/api/v1/transactions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.accessToken())
                        .param("from", "2026-04-05")
                        .param("to", "2026-04-11")
                        .param("categoryId", FOOD_CATEGORY_ID.toString())
                        .param("type", "EXPENSE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(sameDateEarlierCreated.toString()));

        // Invalid pagination and date range
        mockMvc.perform(get("/api/v1/transactions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.accessToken())
                        .param("size", "51"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mockMvc.perform(get("/api/v1/transactions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.accessToken())
                        .param("from", "2026-04-15")
                        .param("to", "2026-04-10"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        // Exact boundary: from == to (single day), size == 1, size == 50, and page beyond last page
        mockMvc.perform(get("/api/v1/transactions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.accessToken())
                        .param("from", "2026-04-10")
                        .param("to", "2026-04-10")
                        .param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(sameDateLaterCreated.toString()));

        mockMvc.perform(get("/api/v1/transactions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.accessToken())
                        .param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.items.length()").value(4));

        mockMvc.perform(get("/api/v1/transactions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.accessToken())
                        .param("page", "5")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.items").isEmpty());
    }

    @Test
    void blocksPatchingToAnotherUsersPrivateCategoryAndSupportsEmptyPatchBody() throws Exception {
        AuthSession userA = registerUser("ca03.patch.cat.a@finora.app");
        AuthSession userB = registerUser("ca03.patch.cat.b@finora.app");
        UUID txA = createTransaction(userA, "EXPENSE", "45.90", FOOD_CATEGORY_ID, "2026-04-10", "Almoço A");

        UUID userBPrivateCategory = UUID.randomUUID();
        jdbcClient.sql("""
                        INSERT INTO categories (id, user_id, name, slug, type, icon_key, is_system)
                        VALUES (:id, :userId, 'Privada B', 'privada-b', 'EXPENSE', 'tag', FALSE)
                        """)
                .param("id", userBPrivateCategory)
                .param("userId", userB.userId())
                .update();

        // User A cannot bind their transaction to User B's private category
        mockMvc.perform(patch("/api/v1/transactions/{id}", txA)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userA.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "categoryId": "%s"
                                }
                                """.formatted(userBPrivateCategory)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value("categoryId"))
                .andExpect(jsonPath("$.errors[0].message").value("Selecione uma categoria."));

        // Empty PATCH body preserves all existing values
        mockMvc.perform(patch("/api/v1/transactions/{id}", txA)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userA.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(txA.toString()))
                .andExpect(jsonPath("$.amount").value("45.90"))
                .andExpect(jsonPath("$.category.id").value(FOOD_CATEGORY_ID.toString()))
                .andExpect(jsonPath("$.description").value("Almoço A"));
    }

    @Test
    void patchesTransactionValidatingInvariantsCategoryCompatibilityAndClearableDescription() throws Exception {
        AuthSession user = registerUser("rf09.patch@finora.app");
        UUID txId = createTransaction(user, "EXPENSE", "45.90", FOOD_CATEGORY_ID, "2026-04-10", "Almoço");

        // Partial update: amount + clear description
        mockMvc.perform(patch("/api/v1/transactions/{id}", txId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "amount": "52.50",
                                  "description": null
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(txId.toString()))
                .andExpect(jsonPath("$.type").value("EXPENSE"))
                .andExpect(jsonPath("$.amount").value("52.50"))
                .andExpect(jsonPath("$.category.id").value(FOOD_CATEGORY_ID.toString()))
                .andExpect(jsonPath("$.occurredAt").value("2026-04-10"))
                .andExpect(jsonPath("$.description").value(nullValue()));

        // Incompatible type change without compatible category -> 422
        mockMvc.perform(patch("/api/v1/transactions/{id}", txId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"INCOME\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INCOMPATIBLE_CATEGORY_TYPE"));

        // Valid type + compatible category change -> 200
        mockMvc.perform(patch("/api/v1/transactions/{id}", txId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "type": "INCOME",
                                  "categoryId": "%s",
                                  "description": "Reembolso"
                                }
                                """.formatted(SALARY_CATEGORY_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("INCOME"))
                .andExpect(jsonPath("$.category.id").value(SALARY_CATEGORY_ID.toString()))
                .andExpect(jsonPath("$.description").value("Reembolso"));

        // Invalid amount -> 400 with exact message
        mockMvc.perform(patch("/api/v1/transactions/{id}", txId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":\"-10.00\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value("amount"))
                .andExpect(jsonPath("$.errors[0].message").value("Informe um valor maior que zero."));
    }

    @Test
    void preservesBothChangesOnConcurrentPatchesToDifferentFieldsAndRejectsStaleUpdate() throws Exception {
        AuthSession user = registerUser("rf09.concurrent.patch@finora.app");
        UUID txId = createTransaction(user, "EXPENSE", "45.90", FOOD_CATEGORY_ID, "2026-04-10", "Almoço original");
        Category food = categoryRepository.findByIdForUser(FOOD_CATEGORY_ID, user.userId()).orElseThrow();

        CountDownLatch rowLocked = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Void> firstPatchTx = executor.submit(() -> {
                transactionOperations.executeWithoutResult(status -> {
                    Transaction locked = transactionRepository
                            .findActiveByIdAndUserIdForUpdate(txId, user.userId())
                            .orElseThrow();
                    rowLocked.countDown();
                    try {
                        Thread.sleep(250);
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException(ex);
                    }
                    Transaction updatedAmount = locked.update(
                            new TransactionDraft(
                                    locked.id(),
                                    locked.userId(),
                                    food,
                                    locked.type(),
                                    Money.of("99.90"),
                                    locked.occurredAt(),
                                    locked.description()
                            ),
                            Instant.now()
                    );
                    assertThat(transactionRepository.updateActive(updatedAmount, locked.updatedAt())).isTrue();
                });
                return null;
            });

            Future<Void> secondPatchHttp = executor.submit(() -> {
                assertThat(rowLocked.await(5, TimeUnit.SECONDS)).isTrue();
                mockMvc.perform(patch("/api/v1/transactions/{id}", txId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.accessToken())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"description\":\"Atualizado concorrentemente\"}"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.amount").value("99.90"))
                        .andExpect(jsonPath("$.description").value("Atualizado concorrentemente"));
                return null;
            });

            firstPatchTx.get(10, TimeUnit.SECONDS);
            secondPatchHttp.get(10, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        // Verify persisted state retains both concurrent updates
        mockMvc.perform(get("/api/v1/transactions/{id}", txId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value("99.90"))
                .andExpect(jsonPath("$.description").value("Atualizado concorrentemente"));

        // Verify optimistic updated_at guard rejects stale direct writes
        Transaction current = transactionRepository.findActiveByIdAndUserId(txId, user.userId()).orElseThrow();
        Instant staleExpectedUpdatedAt = current.updatedAt().minusSeconds(60);
        Transaction staleOverwrite = current.update(
                new TransactionDraft(
                        current.id(),
                        current.userId(),
                        food,
                        current.type(),
                        Money.of("1.00"),
                        current.occurredAt(),
                        "Sobrescrita obsoleta"
                ),
                Instant.now()
        );
        assertThat(transactionRepository.updateActive(staleOverwrite, staleExpectedUpdatedAt)).isFalse();
    }

    private AuthSession registerUser(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "History Tester",
                                  "email": "%s",
                                  "password": "Password123"
                                }
                                """.formatted(email)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return new AuthSession(
                UUID.fromString(json.get("user").get("id").asText()),
                json.get("accessToken").asText()
        );
    }

    private UUID createTransaction(
            AuthSession session,
            String type,
            String amount,
            UUID categoryId,
            String occurredAt,
            String description
    ) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/transactions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "type": "%s",
                                  "amount": "%s",
                                  "categoryId": "%s",
                                  "occurredAt": "%s",
                                  "description": "%s"
                                }
                                """.formatted(type, amount, categoryId, occurredAt, description)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID insertDirectTransaction(
            UUID userId,
            UUID categoryId,
            String type,
            String amount,
            LocalDate occurredAt,
            String description,
            OffsetDateTime createdAt
    ) {
        UUID id = UUID.randomUUID();
        jdbcClient.sql("""
                        INSERT INTO transactions (
                            id, user_id, category_id, type, amount, currency,
                            occurred_at, description, created_at, updated_at, deleted_at
                        ) VALUES (
                            :id, :userId, :categoryId, :type, :amount, 'BRL',
                            :occurredAt, :description, :createdAt, :createdAt, NULL
                        )
                        """)
                .param("id", id)
                .param("userId", userId)
                .param("categoryId", categoryId)
                .param("type", type)
                .param("amount", new BigDecimal(amount))
                .param("occurredAt", occurredAt)
                .param("description", description)
                .param("createdAt", createdAt)
                .update();
        return id;
    }

    private record AuthSession(UUID userId, String accessToken) {
    }
}
