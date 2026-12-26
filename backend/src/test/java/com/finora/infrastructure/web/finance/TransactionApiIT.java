package com.finora.infrastructure.web.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.finora.FinoraApplication;
import com.finora.application.finance.IdempotencyConflictException;
import com.finora.domain.finance.Category;
import com.finora.domain.finance.CategoryRepository;
import com.finora.domain.finance.Money;
import com.finora.domain.finance.Transaction;
import com.finora.domain.finance.TransactionDate;
import com.finora.domain.finance.TransactionDraft;
import com.finora.domain.finance.TransactionRepository;
import com.finora.domain.finance.TransactionType;
import com.finora.domain.idempotency.IdempotencyCompletion;
import com.finora.domain.idempotency.IdempotencyKey;
import com.finora.domain.idempotency.IdempotencyRecord;
import com.finora.domain.idempotency.IdempotencyRepository;
import com.finora.domain.idempotency.IdempotencyReservation;
import com.finora.infrastructure.security.RateLimitFilter;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.transaction.support.TransactionOperations;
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
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@SpringBootTest(classes = FinoraApplication.class)
@AutoConfigureMockMvc
class TransactionApiIT {

    private static final String POSTGRES_IMAGE = "postgres:16-alpine";
    private static final UUID FOOD_CATEGORY_ID = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID SALARY_CATEGORY_ID = UUID.fromString("10000000-0000-4000-8000-000000000007");

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(POSTGRES_IMAGE);

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("finora.security.jwt.secret", () -> "it-transaction-api-jwt-secret-key-at-least-32-bytes!");
        registry.add("finora.security.rate-limit.transaction-mutations-per-minute", () -> "5");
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
    private IdempotencyRepository idempotencyRepository;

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
        jdbcClient.sql("DELETE FROM users").update();
    }

    @Test
    void rejectsUnauthenticatedPostWith401ProblemDetail() throws Exception {
        mockMvc.perform(post("/api/v1/transactions")
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(expensePayload("45.90", FOOD_CATEGORY_ID.toString(), todayIso(), "Almoço")))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void rejectsMissingOrInvalidIdempotencyKeyWith400() throws Exception {
        AuthSession session = registerUser("idem.invalid@finora.app");

        mockMvc.perform(post("/api/v1/transactions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(expensePayload("45.90", FOOD_CATEGORY_ID.toString(), todayIso(), "Almoço")))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INVALID_IDEMPOTENCY_KEY"));

        mockMvc.perform(post("/api/v1/transactions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
                        .header("Idempotency-Key", "not-a-uuid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(expensePayload("45.90", FOOD_CATEGORY_ID.toString(), todayIso(), "Almoço")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_IDEMPOTENCY_KEY"));
    }

    @Test
    void createsTransactionAndReplaysIdenticalRequestWithSingleDatabaseRow() throws Exception {
        AuthSession session = registerUser("ca04.replay@finora.app");
        String idemKey = UUID.randomUUID().toString();
        String payload = expensePayload("45.90", FOOD_CATEGORY_ID.toString(), todayIso(), "Almoço");

        MvcResult firstResult = mockMvc.perform(post("/api/v1/transactions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
                        .header("Idempotency-Key", idemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist("Idempotency-Replayed"))
                .andExpect(jsonPath("$.type").value("EXPENSE"))
                .andExpect(jsonPath("$.amount").value("45.90"))
                .andExpect(jsonPath("$.currency").value("BRL"))
                .andExpect(jsonPath("$.category.id").value(FOOD_CATEGORY_ID.toString()))
                .andExpect(jsonPath("$.category.name").value("Alimentação"))
                .andExpect(jsonPath("$.occurredAt").value(todayIso()))
                .andExpect(jsonPath("$.description").value("Almoço"))
                .andExpect(jsonPath("$.userId").doesNotExist())
                .andExpect(jsonPath("$.deletedAt").doesNotExist())
                .andReturn();

        String createdId = objectMapper.readTree(firstResult.getResponse().getContentAsString())
                .get("id").asText();

        MvcResult replayResult = mockMvc.perform(post("/api/v1/transactions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
                        .header("Idempotency-Key", idemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotency-Replayed", "true"))
                .andExpect(jsonPath("$.id").value(createdId))
                .andExpect(jsonPath("$.amount").value("45.90"))
                .andReturn();

        assertThat(replayResult.getResponse().getContentAsString())
                .isEqualTo(firstResult.getResponse().getContentAsString());

        Integer txCount = jdbcClient.sql("SELECT COUNT(*) FROM transactions WHERE user_id = :userId")
                .param("userId", session.userId())
                .query(Integer.class)
                .single();
        assertThat(txCount).isEqualTo(1);

        BigDecimal storedAmount = jdbcClient.sql("SELECT amount FROM transactions WHERE id = :id")
                .param("id", UUID.fromString(createdId))
                .query(BigDecimal.class)
                .single();
        assertThat(storedAmount).isEqualByComparingTo("45.9000");
    }

    @Test
    void returns409WhenIdempotencyKeyReusedWithDifferentPayloadOrInProgress() throws Exception {
        AuthSession session = registerUser("ca04.conflict@finora.app");
        String completedKey = UUID.randomUUID().toString();

        mockMvc.perform(post("/api/v1/transactions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
                        .header("Idempotency-Key", completedKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(expensePayload("45.90", FOOD_CATEGORY_ID.toString(), todayIso(), "Almoço")))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/transactions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
                        .header("Idempotency-Key", completedKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(expensePayload("99.90", FOOD_CATEGORY_ID.toString(), todayIso(), "Jantar")))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_PAYLOAD"));

        UUID inProgressKey = UUID.randomUUID();
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        jdbcClient.sql("""
                        INSERT INTO idempotency_keys (
                            id, user_id, idempotency_key, request_hash, status, expires_at, created_at, updated_at
                        ) VALUES (
                            :id, :userId, :key, :hash, 'IN_PROGRESS', :expiresAt, :now, :now
                        )
                        """)
                .param("id", UUID.randomUUID())
                .param("userId", session.userId())
                .param("key", inProgressKey)
                .param("hash", "a".repeat(64))
                .param("expiresAt", now.plusHours(24))
                .param("now", now)
                .update();

        mockMvc.perform(post("/api/v1/transactions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
                        .header("Idempotency-Key", inProgressKey.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(expensePayload("10.00", FOOD_CATEGORY_ID.toString(), todayIso(), "Café")))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_IN_PROGRESS"));
    }

    @Test
    void releasesIdempotencyKeyAfter400ValidationErrorAnd422IncompatibleCategory() throws Exception {
        AuthSession session = registerUser("ca04.release@finora.app");
        String idemKeyAfter400 = UUID.randomUUID().toString();

        mockMvc.perform(post("/api/v1/transactions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
                        .header("Idempotency-Key", idemKeyAfter400)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(expensePayload("0", FOOD_CATEGORY_ID.toString(), todayIso(), "Inválido")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value("amount"))
                .andExpect(jsonPath("$.errors[0].message").value("Informe um valor maior que zero."));

        mockMvc.perform(post("/api/v1/transactions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
                        .header("Idempotency-Key", idemKeyAfter400)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(expensePayload("25.50", FOOD_CATEGORY_ID.toString(), todayIso(), "Corrigido")))
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist("Idempotency-Replayed"))
                .andExpect(jsonPath("$.amount").value("25.50"));

        String idemKeyAfter422 = UUID.randomUUID().toString();
        mockMvc.perform(post("/api/v1/transactions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
                        .header("Idempotency-Key", idemKeyAfter422)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(expensePayload("100.00", SALARY_CATEGORY_ID.toString(), todayIso(), "Incompatível")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INCOMPATIBLE_CATEGORY_TYPE"));

        mockMvc.perform(post("/api/v1/transactions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
                        .header("Idempotency-Key", idemKeyAfter422)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "type": "INCOME",
                                  "amount": "100.00",
                                  "categoryId": "%s",
                                  "occurredAt": "%s",
                                  "description": "Salário"
                                }
                                """.formatted(SALARY_CATEGORY_ID, todayIso())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("INCOME"));
    }

    @Test
    void allowsReusingExpiredIdempotencyKeyAsFreshRequest() throws Exception {
        AuthSession session = registerUser("ca04.expired@finora.app");
        UUID expiredKey = UUID.randomUUID();
        OffsetDateTime past = OffsetDateTime.now(ZoneOffset.UTC).minusHours(25);
        jdbcClient.sql("""
                        INSERT INTO idempotency_keys (
                            id, user_id, idempotency_key, request_hash, status,
                            response_status, response_body, expires_at, created_at, updated_at
                        ) VALUES (
                            :id, :userId, :key, :hash, 'COMPLETED',
                            201, CAST('{"id":"old"}' AS jsonb), :expiresAt, :createdAt, :createdAt
                        )
                        """)
                .param("id", UUID.randomUUID())
                .param("userId", session.userId())
                .param("key", expiredKey)
                .param("hash", "c".repeat(64))
                .param("expiresAt", past.plusHours(24))
                .param("createdAt", past)
                .update();

        mockMvc.perform(post("/api/v1/transactions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
                        .header("Idempotency-Key", expiredKey.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(expensePayload("15.00", FOOD_CATEGORY_ID.toString(), todayIso(), "Nova compra")))
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist("Idempotency-Replayed"))
                .andExpect(jsonPath("$.amount").value("15.00"));
    }

    @Test
    void releaseInProgressDeletesOnlyMatchingReservationIdAndExpiredInProgressCanBeRetried() throws Exception {
        AuthSession session = registerUser("ca04.reservation.identity@finora.app");
        UUID key = UUID.randomUUID();
        UUID activeReservationId = UUID.randomUUID();
        UUID staleReservationId = UUID.randomUUID();
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

        jdbcClient.sql("""
                        INSERT INTO idempotency_keys (
                            id, user_id, idempotency_key, request_hash, status, expires_at, created_at, updated_at
                        ) VALUES (
                            :id, :userId, :key, :hash, 'IN_PROGRESS', :expiresAt, :now, :now
                        )
                        """)
                .param("id", activeReservationId)
                .param("userId", session.userId())
                .param("key", key)
                .param("hash", "d".repeat(64))
                .param("expiresAt", now.plusSeconds(60))
                .param("now", now)
                .update();

        // Stale request attempting to release with its old reservationId must NOT remove the newer active reservation
        idempotencyRepository.releaseInProgress(staleReservationId, session.userId(), key);
        assertThat(idempotencyRepository.findByUserIdAndKey(session.userId(), key)).isPresent();

        // Active reservation owner releasing with matching reservationId removes it
        idempotencyRepository.releaseInProgress(activeReservationId, session.userId(), key);
        assertThat(idempotencyRepository.findByUserIdAndKey(session.userId(), key)).isEmpty();

        // Expired IN_PROGRESS (> 60s) is purged on retry and completed record gets 24h TTL
        UUID expiredInProgressKey = UUID.randomUUID();
        OffsetDateTime staleCreated = now.minusSeconds(120);
        jdbcClient.sql("""
                        INSERT INTO idempotency_keys (
                            id, user_id, idempotency_key, request_hash, status, expires_at, created_at, updated_at
                        ) VALUES (
                            :id, :userId, :key, :hash, 'IN_PROGRESS', :expiresAt, :createdAt, :createdAt
                        )
                        """)
                .param("id", UUID.randomUUID())
                .param("userId", session.userId())
                .param("key", expiredInProgressKey)
                .param("hash", "e".repeat(64))
                .param("expiresAt", staleCreated.plusSeconds(60))
                .param("createdAt", staleCreated)
                .update();

        mockMvc.perform(post("/api/v1/transactions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken())
                        .header("Idempotency-Key", expiredInProgressKey.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(expensePayload("30.00", FOOD_CATEGORY_ID.toString(), todayIso(), "Após expirar lock")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amount").value("30.00"));

        var completedRecord = idempotencyRepository.findByUserIdAndKey(session.userId(), expiredInProgressKey).orElseThrow();
        assertThat(completedRecord.expiresAt()).isAfter(now.toInstant().plusSeconds(23 * 3600L));
    }

    @Test
    void rollsBackSavedTransactionWhenOriginalReservationWasReplacedBeforeMarkCompleted() throws Exception {
        AuthSession session = registerUser("ca04.fencing.rollback@finora.app");
        UUID key = UUID.randomUUID();
        UUID staleReservationId = UUID.randomUUID();
        UUID newerReservationId = UUID.randomUUID();
        Instant now = Instant.now();

        // Simulate a newer reservation that replaced an expired stale reservation for the same (userId, key)
        IdempotencyRecord newerReservation = IdempotencyRecord.start(
                new IdempotencyReservation(newerReservationId, session.userId(), IdempotencyKey.of(key), "b".repeat(64)),
                now,
                Duration.ofSeconds(60)
        );
        assertThat(idempotencyRepository.tryReserve(newerReservation, now)).isTrue();

        IdempotencyRecord staleStarted = IdempotencyRecord.start(
                new IdempotencyReservation(staleReservationId, session.userId(), IdempotencyKey.of(key), "a".repeat(64)),
                now.minusSeconds(120),
                Duration.ofSeconds(60)
        );
        IdempotencyRecord staleCompleted = staleStarted.complete(
                new IdempotencyCompletion(201, "{\"id\":\"stale\"}"),
                now,
                Duration.ofHours(24)
        );

        Category food = categoryRepository.findByIdForUser(FOOD_CATEGORY_ID, session.userId()).orElseThrow();
        Transaction tx = Transaction.create(
                new TransactionDraft(
                        UUID.randomUUID(),
                        session.userId(),
                        food,
                        TransactionType.EXPENSE,
                        Money.of("42.00"),
                        TransactionDate.of(LocalDate.now(ZoneOffset.UTC)),
                        "Deve sofrer rollback"
                ),
                now
        );

        assertThatThrownBy(() -> transactionOperations.executeWithoutResult(status -> {
            transactionRepository.save(tx);
            boolean marked = idempotencyRepository.markCompleted(staleReservationId, staleCompleted);
            if (!marked) {
                throw IdempotencyConflictException.inProgress();
            }
        })).isInstanceOf(IdempotencyConflictException.class);

        Integer txCount = jdbcClient.sql("SELECT COUNT(*) FROM transactions WHERE user_id = :userId")
                .param("userId", session.userId())
                .query(Integer.class)
                .single();
        assertThat(txCount).isZero();

        IdempotencyRecord currentRecord = idempotencyRepository.findByUserIdAndKey(session.userId(), key).orElseThrow();
        assertThat(currentRecord.id()).isEqualTo(newerReservationId);
    }

    @Test
    void rateLimitsTransactionMutationsPerAuthenticatedUser() throws Exception {
        AuthSession userA = registerUser("ratelimit.a@finora.app");
        AuthSession userB = registerUser("ratelimit.b@finora.app");

        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/v1/transactions")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + userA.accessToken())
                            .header("Idempotency-Key", UUID.randomUUID().toString())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(expensePayload("10.00", FOOD_CATEGORY_ID.toString(), todayIso(), "Item " + i)))
                    .andExpect(status().isCreated());
        }

        mockMvc.perform(post("/api/v1/transactions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userA.accessToken())
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(expensePayload("10.00", FOOD_CATEGORY_ID.toString(), todayIso(), "Blocked")))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("RATE_LIMIT_EXCEEDED"));

        mockMvc.perform(post("/api/v1/transactions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userB.accessToken())
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(expensePayload("10.00", FOOD_CATEGORY_ID.toString(), todayIso(), "User B allowed")))
                .andExpect(status().isCreated());
    }

    @Test
    void isolatesSameIdempotencyKeyAcrossDistinctUsersAndRejectsOtherUsersPrivateCategory() throws Exception {
        AuthSession userA = registerUser("idem.scope.a@finora.app");
        AuthSession userB = registerUser("idem.scope.b@finora.app");
        String sharedIdemKey = UUID.randomUUID().toString();

        MvcResult resultA = mockMvc.perform(post("/api/v1/transactions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userA.accessToken())
                        .header("Idempotency-Key", sharedIdemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(expensePayload("20.00", FOOD_CATEGORY_ID.toString(), todayIso(), "User A")))
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist("Idempotency-Replayed"))
                .andReturn();

        MvcResult resultB = mockMvc.perform(post("/api/v1/transactions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userB.accessToken())
                        .header("Idempotency-Key", sharedIdemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(expensePayload("35.00", FOOD_CATEGORY_ID.toString(), todayIso(), "User B")))
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist("Idempotency-Replayed"))
                .andReturn();

        String idA = objectMapper.readTree(resultA.getResponse().getContentAsString()).get("id").asText();
        String idB = objectMapper.readTree(resultB.getResponse().getContentAsString()).get("id").asText();
        assertThat(idA).isNotEqualTo(idB);

        // Create a private category owned by User B and verify User A cannot use it (anti-IDOR)
        UUID userBPrivateCategoryId = UUID.randomUUID();
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        jdbcClient.sql("""
                        INSERT INTO categories (id, user_id, name, slug, type, icon_key, is_system, created_at, updated_at)
                        VALUES (:id, :userId, 'Privada B', 'privada-b', 'EXPENSE', 'tag', FALSE, :now, :now)
                        """)
                .param("id", userBPrivateCategoryId)
                .param("userId", userB.userId())
                .param("now", now)
                .update();

        String retryableKey = UUID.randomUUID().toString();
        mockMvc.perform(post("/api/v1/transactions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userA.accessToken())
                        .header("Idempotency-Key", retryableKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(expensePayload("15.00", userBPrivateCategoryId.toString(), todayIso(), "Tentativa IDOR")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value("categoryId"))
                .andExpect(jsonPath("$.errors[0].message").value("Selecione uma categoria."));

        // Key must be released after the 400 validation failure
        assertThat(idempotencyRepository.findByUserIdAndKey(userA.userId(), UUID.fromString(retryableKey))).isEmpty();
    }

    private AuthSession registerUser(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Transaction Tester",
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

    private static String todayIso() {
        return LocalDate.now(ZoneOffset.UTC).toString();
    }

    private static String expensePayload(String amount, String categoryId, String occurredAt, String description) {
        return """
                {
                  "type": "EXPENSE",
                  "amount": "%s",
                  "categoryId": "%s",
                  "occurredAt": "%s",
                  "description": "%s"
                }
                """.formatted(amount, categoryId, occurredAt, description);
    }

    private record AuthSession(UUID userId, String accessToken) {
    }
}
