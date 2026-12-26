package com.finora.infrastructure.web.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.finora.FinoraApplication;
import com.finora.domain.finance.CategoryExpenseTotal;
import com.finora.domain.finance.MonthlyTotals;
import com.finora.domain.finance.TransactionRepository;
import com.finora.infrastructure.security.RateLimitFilter;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@SpringBootTest(classes = FinoraApplication.class)
@AutoConfigureMockMvc
class DashboardApiIT {

    private static final String POSTGRES_IMAGE = "postgres:16-alpine";
    private static final ZoneId SAO_PAULO_ZONE = ZoneId.of("America/Sao_Paulo");
    private static final UUID FOOD_CATEGORY_ID = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID TRANSPORT_CATEGORY_ID = UUID.fromString("10000000-0000-4000-8000-000000000002");
    private static final UUID HEALTH_CATEGORY_ID = UUID.fromString("10000000-0000-4000-8000-000000000004");
    private static final UUID SALARY_CATEGORY_ID = UUID.fromString("10000000-0000-4000-8000-000000000007");
    private static final UUID OTHERS_CATEGORY_ID = UUID.fromString("10000000-0000-4000-8000-000000000008");

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(POSTGRES_IMAGE);

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("finora.security.jwt.secret", () -> "it-dashboard-summary-jwt-secret-key-at-least-32-bytes!");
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
    private PlatformTransactionManager transactionManager;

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
    void rejectsUnauthenticatedRequestWith401() throws Exception {
        mockMvc.perform(get("/api/v1/dashboard/summary").param("month", "2026-04"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void aggregatesMonthlyTotalsExactDecimalBalanceAndCategoryBreakdownWithinMonthBoundaries() throws Exception {
        AuthSession user = registerUser("ca01.dashboard@finora.app");

        // Target month: 2026-04 (boundaries: 2026-04-01 and 2026-04-30)
        createTransaction(user, "INCOME", "3200.00", SALARY_CATEGORY_ID, "2026-04-01", "Salário");
        createTransaction(user, "EXPENSE", "400.00", FOOD_CATEGORY_ID, "2026-04-01", "Mercado");
        createTransaction(user, "EXPENSE", "220.00", FOOD_CATEGORY_ID, "2026-04-15", "Almoço");
        createTransaction(user, "EXPENSE", "415.25", TRANSPORT_CATEGORY_ID, "2026-04-20", "Combustível");
        createTransaction(user, "EXPENSE", "415.25", HEALTH_CATEGORY_ID, "2026-04-30", "Farmácia");

        // Adjacent months must be excluded
        createTransaction(user, "INCOME", "9000.00", SALARY_CATEGORY_ID, "2026-03-31", "Mês anterior");
        createTransaction(user, "EXPENSE", "500.00", FOOD_CATEGORY_ID, "2026-05-01", "Mês seguinte");

        mockMvc.perform(get("/api/v1/dashboard/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.accessToken())
                        .param("month", "2026-04"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.month").value("2026-04"))
                .andExpect(jsonPath("$.currency").value("BRL"))
                .andExpect(jsonPath("$.totalIncome").value("3200.00"))
                .andExpect(jsonPath("$.totalExpense").value("1450.50"))
                .andExpect(jsonPath("$.balance").value("1749.50"))
                .andExpect(jsonPath("$.expensesByCategory.length()").value(3))
                // Ordered by total DESC, categoryName ASC: Alimentação (620.00), Saúde (415.25), Transporte (415.25)
                .andExpect(jsonPath("$.expensesByCategory[0].categoryId").value(FOOD_CATEGORY_ID.toString()))
                .andExpect(jsonPath("$.expensesByCategory[0].categoryName").value("Alimentação"))
                .andExpect(jsonPath("$.expensesByCategory[0].iconKey").value("utensils"))
                .andExpect(jsonPath("$.expensesByCategory[0].total").value("620.00"))
                .andExpect(jsonPath("$.expensesByCategory[0].percentage").value("42.74"))
                .andExpect(jsonPath("$.expensesByCategory[1].categoryId").value(HEALTH_CATEGORY_ID.toString()))
                .andExpect(jsonPath("$.expensesByCategory[1].total").value("415.25"))
                .andExpect(jsonPath("$.expensesByCategory[1].percentage").value("28.63"))
                .andExpect(jsonPath("$.expensesByCategory[2].categoryId").value(TRANSPORT_CATEGORY_ID.toString()))
                .andExpect(jsonPath("$.expensesByCategory[2].total").value("415.25"))
                .andExpect(jsonPath("$.expensesByCategory[2].percentage").value("28.63"));
    }

    @Test
    void isolatesSummaryBetweenUsersAndExcludesSoftDeletedTransactions() throws Exception {
        AuthSession userA = registerUser("ca03.dash.a@finora.app");
        AuthSession userB = registerUser("ca03.dash.b@finora.app");

        createTransaction(userA, "INCOME", "1000.00", SALARY_CATEGORY_ID, "2026-04-05", "Renda A");
        UUID deletedIncomeA = createTransaction(userA, "INCOME", "450.00", SALARY_CATEGORY_ID, "2026-04-05", "Renda Excluída A");
        UUID deletedExpenseA = createTransaction(userA, "EXPENSE", "300.00", FOOD_CATEGORY_ID, "2026-04-06", "Excluída A");
        createTransaction(userA, "EXPENSE", "200.00", TRANSPORT_CATEGORY_ID, "2026-04-07", "Ativa A");

        createTransaction(userB, "INCOME", "5000.00", SALARY_CATEGORY_ID, "2026-04-05", "Renda B");
        createTransaction(userB, "EXPENSE", "900.00", FOOD_CATEGORY_ID, "2026-04-08", "Despesa B");

        // Soft delete both an income and an expense of User A
        mockMvc.perform(delete("/api/v1/transactions/{id}", deletedIncomeA)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userA.accessToken()))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/v1/transactions/{id}", deletedExpenseA)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userA.accessToken()))
                .andExpect(status().isNoContent());

        // User A sees only their active transactions (1000.00 income, 200.00 expense, 800.00 balance)
        mockMvc.perform(get("/api/v1/dashboard/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userA.accessToken())
                        .param("month", "2026-04"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalIncome").value("1000.00"))
                .andExpect(jsonPath("$.totalExpense").value("200.00"))
                .andExpect(jsonPath("$.balance").value("800.00"))
                .andExpect(jsonPath("$.expensesByCategory.length()").value(1))
                .andExpect(jsonPath("$.expensesByCategory[0].categoryId").value(TRANSPORT_CATEGORY_ID.toString()))
                .andExpect(jsonPath("$.expensesByCategory[0].percentage").value("100.00"));

        // User B sees only their own transactions
        mockMvc.perform(get("/api/v1/dashboard/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userB.accessToken())
                        .param("month", "2026-04"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalIncome").value("5000.00"))
                .andExpect(jsonPath("$.totalExpense").value("900.00"))
                .andExpect(jsonPath("$.balance").value("4100.00"))
                .andExpect(jsonPath("$.expensesByCategory.length()").value(1))
                .andExpect(jsonPath("$.expensesByCategory[0].categoryId").value(FOOD_CATEGORY_ID.toString()));
    }

    @Test
    void returnsZeroTotalsForEmptyMonthDefaultsMonthAndRejectsInvalidMonthWith400() throws Exception {
        AuthSession user = registerUser("rf05.empty@finora.app");
        String currentSaoPauloMonth = YearMonth.now(SAO_PAULO_ZONE).toString();

        mockMvc.perform(get("/api/v1/dashboard/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.accessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.month").value(currentSaoPauloMonth))
                .andExpect(jsonPath("$.currency").value("BRL"))
                .andExpect(jsonPath("$.totalIncome").value("0.00"))
                .andExpect(jsonPath("$.totalExpense").value("0.00"))
                .andExpect(jsonPath("$.balance").value("0.00"))
                .andExpect(jsonPath("$.expensesByCategory").isArray())
                .andExpect(jsonPath("$.expensesByCategory").isEmpty());

        mockMvc.perform(get("/api/v1/dashboard/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.accessToken())
                        .param("month", "2026-13"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value("month"));
    }

    @Test
    void handlesIncomeOnlyNegativeBalanceBothCategorySeparationAndDecimalPrecision() throws Exception {
        AuthSession user = registerUser("ca01.edge.dashboard@finora.app");

        // 2026-01: income-only month
        createTransaction(user, "INCOME", "1500.00", SALARY_CATEGORY_ID, "2026-01-10", "Salário Jan");

        // 2026-02: expense-only month (negative balance) + classic IEEE-754 precision trap (0.10 + 0.20 = 0.30)
        createTransaction(user, "EXPENSE", "0.10", FOOD_CATEGORY_ID, "2026-02-01", "Centavos 1");
        createTransaction(user, "EXPENSE", "0.20", FOOD_CATEGORY_ID, "2026-02-28", "Centavos 2");

        // 2026-03: BOTH category ("Outros") receives both INCOME and EXPENSE; breakdown must count EXPENSE only
        createTransaction(user, "INCOME", "500.00", OTHERS_CATEGORY_ID, "2026-03-05", "Reembolso");
        createTransaction(user, "EXPENSE", "125.00", OTHERS_CATEGORY_ID, "2026-03-06", "Taxa avulsa");

        mockMvc.perform(get("/api/v1/dashboard/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.accessToken())
                        .param("month", "2026-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalIncome").isString())
                .andExpect(jsonPath("$.totalIncome").value("1500.00"))
                .andExpect(jsonPath("$.totalExpense").isString())
                .andExpect(jsonPath("$.totalExpense").value("0.00"))
                .andExpect(jsonPath("$.balance").isString())
                .andExpect(jsonPath("$.balance").value("1500.00"))
                .andExpect(jsonPath("$.expensesByCategory").isArray())
                .andExpect(jsonPath("$.expensesByCategory").isEmpty());

        mockMvc.perform(get("/api/v1/dashboard/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.accessToken())
                        .param("month", "2026-02"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalIncome").isString())
                .andExpect(jsonPath("$.totalIncome").value("0.00"))
                .andExpect(jsonPath("$.totalExpense").isString())
                .andExpect(jsonPath("$.totalExpense").value("0.30"))
                .andExpect(jsonPath("$.balance").isString())
                .andExpect(jsonPath("$.balance").value("-0.30"))
                .andExpect(jsonPath("$.expensesByCategory.length()").value(1))
                .andExpect(jsonPath("$.expensesByCategory[0].categoryId").value(FOOD_CATEGORY_ID.toString()))
                .andExpect(jsonPath("$.expensesByCategory[0].total").isString())
                .andExpect(jsonPath("$.expensesByCategory[0].total").value("0.30"))
                .andExpect(jsonPath("$.expensesByCategory[0].percentage").isString())
                .andExpect(jsonPath("$.expensesByCategory[0].percentage").value("100.00"));

        mockMvc.perform(get("/api/v1/dashboard/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.accessToken())
                        .param("month", "2026-03"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalIncome").value("500.00"))
                .andExpect(jsonPath("$.totalExpense").value("125.00"))
                .andExpect(jsonPath("$.balance").value("375.00"))
                .andExpect(jsonPath("$.expensesByCategory.length()").value(1))
                .andExpect(jsonPath("$.expensesByCategory[0].categoryId").value(OTHERS_CATEGORY_ID.toString()))
                .andExpect(jsonPath("$.expensesByCategory[0].categoryName").value("Outros"))
                .andExpect(jsonPath("$.expensesByCategory[0].total").value("125.00"))
                .andExpect(jsonPath("$.expensesByCategory[0].percentage").value("100.00"));
    }

    @Test
    void preservesConsistentSnapshotBetweenTotalsAndCategoriesUnderConcurrentWrites() throws Exception {
        AuthSession user = registerUser("rf05.concurrent.snapshot@finora.app");
        createTransaction(user, "INCOME", "2000.00", SALARY_CATEGORY_ID, "2026-04-01", "Salário");
        createTransaction(user, "EXPENSE", "150.00", FOOD_CATEGORY_ID, "2026-04-05", "Mercado");

        LocalDate from = LocalDate.of(2026, 4, 1);
        LocalDate to = LocalDate.of(2026, 4, 30);

        TransactionTemplate repeatableReadTemplate = new TransactionTemplate(transactionManager);
        repeatableReadTemplate.setReadOnly(true);
        repeatableReadTemplate.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);

        CountDownLatch firstQueryDone = new CountDownLatch(1);
        CountDownLatch concurrentWriteCommitted = new CountDownLatch(1);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<Void> concurrentWriter = executor.submit(() -> {
                assertThat(firstQueryDone.await(5, TimeUnit.SECONDS)).isTrue();
                createTransaction(user, "EXPENSE", "350.00", TRANSPORT_CATEGORY_ID, "2026-04-10", "Concorrente");
                concurrentWriteCommitted.countDown();
                return null;
            });

            repeatableReadTemplate.executeWithoutResult(status -> {
                MonthlyTotals totals = transactionRepository.summarizeMonthlyTotals(user.userId(), from, to);
                firstQueryDone.countDown();
                try {
                    assertThat(concurrentWriteCommitted.await(5, TimeUnit.SECONDS)).isTrue();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(ex);
                }
                List<CategoryExpenseTotal> categories =
                        transactionRepository.summarizeMonthlyExpensesByCategory(user.userId(), from, to);

                BigDecimal sumOfCategories = categories.stream()
                        .map(CategoryExpenseTotal::total)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);

                assertThat(totals.totalExpense()).isEqualByComparingTo("150.00");
                assertThat(sumOfCategories).isEqualByComparingTo(totals.totalExpense());
                assertThat(categories).hasSize(1);
            });

            concurrentWriter.get(10, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        // Subsequent HTTP request sees the committed concurrent write consistently in both totals and categories
        mockMvc.perform(get("/api/v1/dashboard/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.accessToken())
                        .param("month", "2026-04"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalIncome").value("2000.00"))
                .andExpect(jsonPath("$.totalExpense").value("500.00"))
                .andExpect(jsonPath("$.balance").value("1500.00"))
                .andExpect(jsonPath("$.expensesByCategory.length()").value(2))
                .andExpect(jsonPath("$.expensesByCategory[0].total").value("350.00"))
                .andExpect(jsonPath("$.expensesByCategory[1].total").value("150.00"));
    }

    private AuthSession registerUser(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Dashboard Tester",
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

    private record AuthSession(UUID userId, String accessToken) {
    }
}
