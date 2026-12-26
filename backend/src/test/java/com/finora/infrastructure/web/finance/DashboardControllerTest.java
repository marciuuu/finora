package com.finora.infrastructure.web.finance;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.finora.application.finance.GetDashboardSummaryUseCase;
import com.finora.application.finance.TransactionValidationException;
import com.finora.application.finance.ValidationFailure;
import com.finora.domain.finance.CategoryExpenseTotal;
import com.finora.domain.finance.DashboardSummary;
import com.finora.domain.finance.MonthlyTotals;
import com.finora.infrastructure.security.AuthenticatedUser;
import com.finora.infrastructure.security.CookieService;
import com.finora.infrastructure.web.GlobalExceptionHandler;
import com.finora.infrastructure.web.ProblemDetailFactory;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.http.converter.json.ProblemDetailJacksonMixin;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

class DashboardControllerTest {

    private static final UUID USER_ID = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID FOOD_ID = UUID.fromString("10000000-0000-4000-8000-000000000001");

    private GetDashboardSummaryUseCase getDashboardSummaryUseCase;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        getDashboardSummaryUseCase = mock(GetDashboardSummaryUseCase.class);
        CookieService cookieService = mock(CookieService.class);

        DashboardController controller = new DashboardController(getDashboardSummaryUseCase);
        GlobalExceptionHandler exceptionHandler = new GlobalExceptionHandler(new ProblemDetailFactory(), cookieService);

        ObjectMapper objectMapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        objectMapper.addMixIn(ProblemDetail.class, ProblemDetailJacksonMixin.class);

        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(exceptionHandler)
                .setCustomArgumentResolvers(new FixedAuthenticatedUserResolver())
                .setMessageConverters(new MappingJackson2HttpMessageConverter(objectMapper))
                .build();
    }

    @Test
    void returnsDashboardSummaryWithDecimalStringsMatchingContract() throws Exception {
        DashboardSummary summary = DashboardSummary.of(
                YearMonth.of(2026, 4),
                new MonthlyTotals(new BigDecimal("3200.00"), new BigDecimal("1450.50")),
                List.of(new CategoryExpenseTotal(FOOD_ID, "Alimentação", "utensils", new BigDecimal("620.00")))
        );
        when(getDashboardSummaryUseCase.execute(USER_ID, "2026-04")).thenReturn(summary);

        mockMvc.perform(get("/api/v1/dashboard/summary").param("month", "2026-04"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.month").value("2026-04"))
                .andExpect(jsonPath("$.currency").value("BRL"))
                .andExpect(jsonPath("$.totalIncome").isString())
                .andExpect(jsonPath("$.totalIncome").value("3200.00"))
                .andExpect(jsonPath("$.totalExpense").isString())
                .andExpect(jsonPath("$.totalExpense").value("1450.50"))
                .andExpect(jsonPath("$.balance").isString())
                .andExpect(jsonPath("$.balance").value("1749.50"))
                .andExpect(jsonPath("$.expensesByCategory.length()").value(1))
                .andExpect(jsonPath("$.expensesByCategory[0].categoryId").value(FOOD_ID.toString()))
                .andExpect(jsonPath("$.expensesByCategory[0].categoryName").value("Alimentação"))
                .andExpect(jsonPath("$.expensesByCategory[0].iconKey").value("utensils"))
                .andExpect(jsonPath("$.expensesByCategory[0].total").isString())
                .andExpect(jsonPath("$.expensesByCategory[0].total").value("620.00"))
                .andExpect(jsonPath("$.expensesByCategory[0].percentage").isString())
                .andExpect(jsonPath("$.expensesByCategory[0].percentage").value("42.74"))
                .andExpect(jsonPath("$.userId").doesNotExist());

        verify(getDashboardSummaryUseCase).execute(USER_ID, "2026-04");
    }

    @Test
    void returnsEmptyMonthSummaryWithZeroDecimalStringsWhenMonthParamIsOmitted() throws Exception {
        DashboardSummary emptySummary = DashboardSummary.of(
                YearMonth.of(2026, 4),
                new MonthlyTotals(BigDecimal.ZERO, BigDecimal.ZERO),
                List.of()
        );
        when(getDashboardSummaryUseCase.execute(USER_ID, null)).thenReturn(emptySummary);

        mockMvc.perform(get("/api/v1/dashboard/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.month").value("2026-04"))
                .andExpect(jsonPath("$.currency").value("BRL"))
                .andExpect(jsonPath("$.totalIncome").value("0.00"))
                .andExpect(jsonPath("$.totalExpense").value("0.00"))
                .andExpect(jsonPath("$.balance").value("0.00"))
                .andExpect(jsonPath("$.expensesByCategory").isArray())
                .andExpect(jsonPath("$.expensesByCategory").isEmpty());

        verify(getDashboardSummaryUseCase).execute(USER_ID, null);
    }

    @Test
    void mapsInvalidMonthTo400ProblemDetail() throws Exception {
        when(getDashboardSummaryUseCase.execute(USER_ID, "2026-13"))
                .thenThrow(new TransactionValidationException(
                        List.of(new ValidationFailure("month", "Informe um mês válido no formato AAAA-MM."))
                ));

        mockMvc.perform(get("/api/v1/dashboard/summary").param("month", "2026-13"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value("month"));
    }

    @Test
    void serializesNegativeBalanceAsDecimalStringAndPassesBlankMonthToUseCase() throws Exception {
        DashboardSummary deficit = DashboardSummary.of(
                YearMonth.of(2026, 4),
                new MonthlyTotals(new BigDecimal("100.00"), new BigDecimal("250.75")),
                List.of(new CategoryExpenseTotal(FOOD_ID, "Alimentação", "utensils", new BigDecimal("250.75")))
        );
        when(getDashboardSummaryUseCase.execute(USER_ID, "   ")).thenReturn(deficit);

        mockMvc.perform(get("/api/v1/dashboard/summary").param("month", "   "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalIncome").isString())
                .andExpect(jsonPath("$.totalIncome").value("100.00"))
                .andExpect(jsonPath("$.totalExpense").isString())
                .andExpect(jsonPath("$.totalExpense").value("250.75"))
                .andExpect(jsonPath("$.balance").isString())
                .andExpect(jsonPath("$.balance").value("-150.75"))
                .andExpect(jsonPath("$.expensesByCategory[0].percentage").isString())
                .andExpect(jsonPath("$.expensesByCategory[0].percentage").value("100.00"));

        verify(getDashboardSummaryUseCase).execute(USER_ID, "   ");
    }

    @Test
    void mapsUnexpectedErrorTo500ProblemDetailWithoutLeakingDetails() throws Exception {
        when(getDashboardSummaryUseCase.execute(USER_ID, "2026-04"))
                .thenThrow(new IllegalStateException("sensitive-db-error"));

        mockMvc.perform(get("/api/v1/dashboard/summary").param("month", "2026-04"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INTERNAL_SERVER_ERROR"))
                .andExpect(jsonPath("$.trace").doesNotExist())
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("sensitive-db-error")
                )));
    }

    private static final class FixedAuthenticatedUserResolver implements HandlerMethodArgumentResolver {
        @Override
        public boolean supportsParameter(MethodParameter parameter) {
            return parameter.hasParameterAnnotation(AuthenticationPrincipal.class)
                    && AuthenticatedUser.class.isAssignableFrom(parameter.getParameterType());
        }

        @Override
        public Object resolveArgument(
                MethodParameter parameter,
                ModelAndViewContainer mavContainer,
                NativeWebRequest webRequest,
                WebDataBinderFactory binderFactory
        ) {
            return new AuthenticatedUser(USER_ID, "lucas@finora.app");
        }
    }
}
