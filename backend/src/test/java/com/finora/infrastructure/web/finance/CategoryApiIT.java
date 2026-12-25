package com.finora.infrastructure.web.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.finora.FinoraApplication;
import com.finora.domain.finance.Category;
import com.finora.domain.finance.CategoryRepository;
import com.finora.infrastructure.security.RateLimitFilter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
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
class CategoryApiIT {

    private static final String POSTGRES_IMAGE = "postgres:16-alpine";
    private static final UUID FOOD_CATEGORY_ID = UUID.fromString("10000000-0000-4000-8000-000000000001");

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(POSTGRES_IMAGE);

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("finora.security.jwt.secret", () -> "it-category-api-jwt-secret-key-at-least-32-bytes!");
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
    private CategoryRepository categoryRepository;

    @BeforeEach
    void setUp() {
        rateLimitFilter.resetBuckets();
    }

    @AfterEach
    void cleanUp() {
        jdbcClient.sql("DELETE FROM users").update();
    }

    @Test
    void rejectsUnauthenticatedRequestWith401ProblemDetail() throws Exception {
        mockMvc.perform(get("/api/v1/categories"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void listsAllSeededCategoriesAndFiltersByExpenseAndIncomeWithBothIncluded() throws Exception {
        String accessToken = registerAndGetAccessToken();

        MvcResult allResult = mockMvc.perform(get("/api/v1/categories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.items.length()").value(8))
                .andReturn();

        List<String> allSlugs = extractSlugs(allResult);
        assertThat(allSlugs).containsExactly(
                "alimentacao",
                "educacao",
                "lazer",
                "moradia",
                "salario-renda",
                "saude",
                "transporte",
                "outros"
        );

        MvcResult expenseResult = mockMvc.perform(get("/api/v1/categories")
                        .param("type", "EXPENSE")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(7))
                .andReturn();

        assertThat(extractSlugs(expenseResult)).containsExactly(
                "alimentacao",
                "educacao",
                "lazer",
                "moradia",
                "saude",
                "transporte",
                "outros"
        );

        MvcResult incomeResult = mockMvc.perform(get("/api/v1/categories")
                        .param("type", "INCOME")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andReturn();

        assertThat(extractSlugs(incomeResult)).containsExactly("salario-renda", "outros");

        mockMvc.perform(get("/api/v1/categories")
                        .param("type", "INVALID")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));

        mockMvc.perform(get("/api/v1/categories")
                        .param("type", "BOTH")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));

        mockMvc.perform(get("/api/v1/categories")
                        .param("type", "expense")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    void repositoryFindsSeededCategoryAndBlocksOtherUsersPrivateCategory() throws Exception {
        UUID userA = registerAndGetUserId("usera.cat@finora.app");
        UUID userB = registerAndGetUserId("userb.cat@finora.app");

        Optional<Category> foundSystem = categoryRepository.findByIdForUser(FOOD_CATEGORY_ID, userA);
        assertThat(foundSystem).isPresent();
        assertThat(foundSystem.get().slug()).isEqualTo("alimentacao");
        assertThat(foundSystem.get().isSystem()).isTrue();

        UUID privateCategoryId = UUID.randomUUID();
        jdbcClient.sql("""
                        INSERT INTO categories (id, user_id, name, slug, type, icon_key, is_system)
                        VALUES (:id, :userId, 'Assinaturas', 'assinaturas', 'EXPENSE', 'tag', FALSE)
                        """)
                .param("id", privateCategoryId)
                .param("userId", userA)
                .update();

        assertThat(categoryRepository.findByIdForUser(privateCategoryId, userA)).isPresent();
        assertThat(categoryRepository.findByIdForUser(privateCategoryId, userB)).isEmpty();
        assertThat(categoryRepository.findByIdForUser(UUID.randomUUID(), userA)).isEmpty();
    }

    private UUID registerAndGetUserId(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Category Owner",
                                  "email": "%s",
                                  "password": "Password123"
                                }
                                """.formatted(email)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return UUID.fromString(json.get("user").get("id").asText());
    }

    private String registerAndGetAccessToken() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Maria Finance",
                                  "email": "maria.finance@finora.app",
                                  "password": "Password123"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("accessToken").asText();
    }

    private List<String> extractSlugs(MvcResult result) throws Exception {
        JsonNode items = objectMapper.readTree(result.getResponse().getContentAsString()).get("items");
        List<String> slugs = new ArrayList<>();
        for (JsonNode item : items) {
            slugs.add(item.get("slug").asText());
        }
        return slugs;
    }
}
