package com.finora.infrastructure.web.finance;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.finora.application.finance.ListCategoriesUseCase;
import com.finora.domain.finance.Category;
import com.finora.domain.finance.CategoryType;
import com.finora.domain.finance.TransactionType;
import com.finora.infrastructure.security.CookieService;
import com.finora.infrastructure.web.GlobalExceptionHandler;
import com.finora.infrastructure.web.ProblemDetailFactory;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class CategoryControllerTest {

    private static final Instant NOW = Instant.parse("2026-04-12T12:00:00Z");

    private ListCategoriesUseCase listCategoriesUseCase;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        listCategoriesUseCase = mock(ListCategoriesUseCase.class);
        CategoryController controller = new CategoryController(listCategoriesUseCase);
        GlobalExceptionHandler exceptionHandler = new GlobalExceptionHandler(
                new ProblemDetailFactory(),
                mock(CookieService.class)
        );
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(exceptionHandler)
                .build();
    }

    @Test
    void returnsAllCategoriesWhenTypeParamOmitted() throws Exception {
        UUID foodId = UUID.fromString("10000000-0000-4000-8000-000000000001");
        when(listCategoriesUseCase.listAll()).thenReturn(List.of(
                new Category(foodId, null, "Alimentação", "alimentacao", CategoryType.EXPENSE, "utensils", true, NOW, NOW)
        ));

        mockMvc.perform(get("/api/v1/categories"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.items[0].id").value(foodId.toString()))
                .andExpect(jsonPath("$.items[0].name").value("Alimentação"))
                .andExpect(jsonPath("$.items[0].slug").value("alimentacao"))
                .andExpect(jsonPath("$.items[0].type").value("EXPENSE"))
                .andExpect(jsonPath("$.items[0].iconKey").value("utensils"))
                .andExpect(jsonPath("$.items[0].isSystem").value(true));
    }

    @Test
    void filtersCategoriesWhenValidTypeParamProvided() throws Exception {
        UUID salaryId = UUID.fromString("10000000-0000-4000-8000-000000000007");
        UUID otherId = UUID.fromString("10000000-0000-4000-8000-000000000008");
        when(listCategoriesUseCase.listByType(TransactionType.INCOME)).thenReturn(List.of(
                new Category(salaryId, null, "Salário/Renda", "salario-renda", CategoryType.INCOME, "wallet", true, NOW, NOW),
                new Category(otherId, null, "Outros", "outros", CategoryType.BOTH, "tag", true, NOW, NOW)
        ));

        mockMvc.perform(get("/api/v1/categories").param("type", "INCOME"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].slug").value("salario-renda"))
                .andExpect(jsonPath("$.items[1].slug").value("outros"));
    }

    @Test
    void returns400ProblemDetailWhenTypeParamIsInvalid() throws Exception {
        mockMvc.perform(get("/api/v1/categories").param("type", "INVALID"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    void returns500ProblemDetailWhenPersistenceHydrationThrowsIllegalArgumentException() throws Exception {
        when(listCategoriesUseCase.listAll())
                .thenThrow(new IllegalArgumentException("No enum constant CategoryType.CORRUPTED"));

        mockMvc.perform(get("/api/v1/categories"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INTERNAL_SERVER_ERROR"));
    }

    @Test
    void rejectsBothAndLowercaseTypeParamsAndDoesNotExposeInternalFields() throws Exception {
        mockMvc.perform(get("/api/v1/categories").param("type", "BOTH"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));

        mockMvc.perform(get("/api/v1/categories").param("type", "expense"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));

        UUID foodId = UUID.fromString("10000000-0000-4000-8000-000000000001");
        when(listCategoriesUseCase.listAll()).thenReturn(List.of(
                new Category(foodId, null, "Alimentação", "alimentacao", CategoryType.EXPENSE, "utensils", true, NOW, NOW)
        ));

        mockMvc.perform(get("/api/v1/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].userId").doesNotExist())
                .andExpect(jsonPath("$.items[0].createdAt").doesNotExist())
                .andExpect(jsonPath("$.items[0].updatedAt").doesNotExist());
    }
}
