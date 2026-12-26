package com.finora.application.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.finora.domain.finance.CategoryExpenseTotal;
import com.finora.domain.finance.CurrencyCode;
import com.finora.domain.finance.DashboardSummary;
import com.finora.domain.finance.MonthlyTotals;
import com.finora.domain.finance.TransactionRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;

class GetDashboardSummaryUseCaseTest {

    private static final UUID USER_ID = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID FOOD_ID = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID TRANSPORT_ID = UUID.fromString("10000000-0000-4000-8000-000000000002");

    private TransactionRepository transactionRepository;
    private PlatformTransactionManager transactionManager;
    private Clock fixedClock;
    private GetDashboardSummaryUseCase useCase;

    @BeforeEach
    void setUp() {
        transactionRepository = mock(TransactionRepository.class);
        transactionManager = mock(PlatformTransactionManager.class);
        when(transactionManager.getTransaction(any())).thenAnswer(inv -> new SimpleTransactionStatus());
        // 2026-05-01T01:30:00Z is still 2026-04-30T22:30:00-03:00 in America/Sao_Paulo
        fixedClock = Clock.fixed(Instant.parse("2026-05-01T01:30:00Z"), ZoneOffset.UTC);
        useCase = new GetDashboardSummaryUseCase(transactionRepository, transactionManager, fixedClock);
    }

    @Test
    void defaultsToCurrentMonthInSaoPauloTimezoneWhenMonthIsOmittedOrBlank() {
        when(transactionRepository.summarizeMonthlyTotals(
                USER_ID, LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 30)
        )).thenReturn(new MonthlyTotals(BigDecimal.ZERO, BigDecimal.ZERO));
        when(transactionRepository.summarizeMonthlyExpensesByCategory(
                USER_ID, LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 30)
        )).thenReturn(List.of());

        DashboardSummary summaryFromNull = useCase.execute(USER_ID, null);
        DashboardSummary summaryFromBlank = useCase.execute(USER_ID, "   ");

        assertThat(summaryFromNull.month()).isEqualTo(YearMonth.of(2026, 4));
        assertThat(summaryFromNull.currency()).isEqualTo(CurrencyCode.BRL);
        assertThat(summaryFromNull.totalIncome()).isEqualByComparingTo("0.00");
        assertThat(summaryFromNull.totalExpense()).isEqualByComparingTo("0.00");
        assertThat(summaryFromNull.balance()).isEqualByComparingTo("0.00");
        assertThat(summaryFromNull.expensesByCategory()).isEmpty();
        assertThat(summaryFromBlank.month()).isEqualTo(YearMonth.of(2026, 4));
    }

    @Test
    void calculatesExactMonthlyTotalsBalanceAndHalfEvenCategoryPercentages() {
        when(transactionRepository.summarizeMonthlyTotals(
                USER_ID, LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 28)
        )).thenReturn(new MonthlyTotals(new BigDecimal("3200.0000"), new BigDecimal("1450.5000")));
        when(transactionRepository.summarizeMonthlyExpensesByCategory(
                USER_ID, LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 28)
        )).thenReturn(List.of(
                new CategoryExpenseTotal(FOOD_ID, "Alimentação", "utensils", new BigDecimal("620.0000")),
                new CategoryExpenseTotal(TRANSPORT_ID, "Transporte", "car", new BigDecimal("830.5000"))
        ));

        DashboardSummary summary = useCase.execute(USER_ID, " 2026-02 ");

        assertThat(summary.month()).isEqualTo(YearMonth.of(2026, 2));
        assertThat(summary.totalIncome()).isEqualByComparingTo("3200.00");
        assertThat(summary.totalExpense()).isEqualByComparingTo("1450.50");
        assertThat(summary.balance()).isEqualByComparingTo("1749.50");
        assertThat(summary.expensesByCategory()).hasSize(2);
        assertThat(summary.expensesByCategory().get(0).total()).isEqualByComparingTo("620.00");
        assertThat(summary.expensesByCategory().get(0).percentage()).isEqualByComparingTo("42.74");
        assertThat(summary.expensesByCategory().get(1).total()).isEqualByComparingTo("830.50");
        assertThat(summary.expensesByCategory().get(1).percentage()).isEqualByComparingTo("57.26");

        verify(transactionRepository).summarizeMonthlyTotals(
                USER_ID, LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 28)
        );
        verify(transactionRepository).summarizeMonthlyExpensesByCategory(
                USER_ID, LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 28)
        );
    }

    @Test
    void handlesLeapYearFebruaryEndDateCorrectly() {
        when(transactionRepository.summarizeMonthlyTotals(any(), any(), any()))
                .thenReturn(new MonthlyTotals(BigDecimal.ZERO, BigDecimal.ZERO));
        when(transactionRepository.summarizeMonthlyExpensesByCategory(any(), any(), any()))
                .thenReturn(List.of());

        useCase.execute(USER_ID, "2024-02");

        verify(transactionRepository).summarizeMonthlyTotals(
                USER_ID, LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 29)
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "2026-4", "2026-13", "2026-00", "26-04", "2026/04",
            "2026-04-01", "abc", "+2026-04", "-2026-04", "abcd-01", "2026-04a"
    })
    void rejectsInvalidMonthFormatWithoutStartingTransaction(String invalidMonth) {
        assertThatThrownBy(() -> useCase.execute(USER_ID, invalidMonth))
                .isInstanceOf(TransactionValidationException.class)
                .satisfies(ex -> {
                    TransactionValidationException validationEx = (TransactionValidationException) ex;
                    assertThat(validationEx.errors()).hasSize(1);
                    assertThat(validationEx.errors().get(0).field()).isEqualTo("month");
                });

        verifyNoInteractions(transactionManager);
        verifyNoInteractions(transactionRepository);
    }

    @Test
    void rollsOverToNewMonthAtExactSaoPauloMidnightBoundary() {
        // 2026-05-01T03:00:00Z is 2026-05-01T00:00:00-03:00 in America/Sao_Paulo
        Clock rolloverClock = Clock.fixed(Instant.parse("2026-05-01T03:00:00Z"), ZoneOffset.UTC);
        GetDashboardSummaryUseCase rolloverUseCase =
                new GetDashboardSummaryUseCase(transactionRepository, transactionManager, rolloverClock);

        when(transactionRepository.summarizeMonthlyTotals(
                USER_ID, LocalDate.of(2026, 5, 1), LocalDate.of(2026, 5, 31)
        )).thenReturn(new MonthlyTotals(BigDecimal.ZERO, BigDecimal.ZERO));
        when(transactionRepository.summarizeMonthlyExpensesByCategory(
                USER_ID, LocalDate.of(2026, 5, 1), LocalDate.of(2026, 5, 31)
        )).thenReturn(List.of());

        DashboardSummary summary = rolloverUseCase.execute(USER_ID, null);

        assertThat(summary.month()).isEqualTo(YearMonth.of(2026, 5));
        verify(transactionRepository).summarizeMonthlyTotals(
                USER_ID, LocalDate.of(2026, 5, 1), LocalDate.of(2026, 5, 31)
        );
    }

    @Test
    void computesNegativeBalanceAndHalfEvenScaleFromFourDecimalTotals() {
        when(transactionRepository.summarizeMonthlyTotals(
                USER_ID, LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 30)
        )).thenReturn(new MonthlyTotals(new BigDecimal("0.1050"), new BigDecimal("0.3150")));
        when(transactionRepository.summarizeMonthlyExpensesByCategory(
                USER_ID, LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 30)
        )).thenReturn(List.of(
                new CategoryExpenseTotal(FOOD_ID, "Alimentação", "utensils", new BigDecimal("0.3150"))
        ));

        DashboardSummary summary = useCase.execute(USER_ID, "2026-04");

        // HALF_EVEN: 0.1050 -> 0.10, 0.3150 -> 0.32, balance = -0.22
        assertThat(summary.totalIncome()).isEqualByComparingTo("0.10");
        assertThat(summary.totalExpense()).isEqualByComparingTo("0.32");
        assertThat(summary.balance()).isEqualByComparingTo("-0.22");
        assertThat(summary.expensesByCategory().get(0).total()).isEqualByComparingTo("0.32");
        assertThat(summary.expensesByCategory().get(0).percentage()).isEqualByComparingTo("100.00");
    }

    @Test
    void rejectsNullUserIdAndNullDependenciesWithoutStartingTransaction() {
        assertThatThrownBy(() -> useCase.execute(null, "2026-04"))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new GetDashboardSummaryUseCase(null, transactionManager, fixedClock))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new GetDashboardSummaryUseCase(transactionRepository, null, fixedClock))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new GetDashboardSummaryUseCase(transactionRepository, transactionManager, null))
                .isInstanceOf(NullPointerException.class);

        verifyNoInteractions(transactionManager);
        verifyNoInteractions(transactionRepository);
    }

    @Test
    void rollsBackTransactionWhenRepositoryThrowsDuringAggregation() {
        when(transactionRepository.summarizeMonthlyTotals(any(), any(), any()))
                .thenThrow(new IllegalStateException("database unavailable"));

        assertThatThrownBy(() -> useCase.execute(USER_ID, "2026-04"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("database unavailable");

        verify(transactionManager).rollback(any(TransactionStatus.class));
    }

    @Test
    void executesBothQueriesInsideReadOnlyRepeatableReadTransaction() {
        when(transactionRepository.summarizeMonthlyTotals(any(), any(), any()))
                .thenReturn(new MonthlyTotals(BigDecimal.ZERO, BigDecimal.ZERO));
        when(transactionRepository.summarizeMonthlyExpensesByCategory(any(), any(), any()))
                .thenReturn(List.of());

        useCase.execute(USER_ID, "2026-04");

        ArgumentCaptor<TransactionDefinition> defCaptor = ArgumentCaptor.forClass(TransactionDefinition.class);
        verify(transactionManager).getTransaction(defCaptor.capture());
        verify(transactionManager).commit(any(TransactionStatus.class));

        TransactionDefinition definition = defCaptor.getValue();
        assertThat(definition.isReadOnly()).isTrue();
        assertThat(definition.getIsolationLevel()).isEqualTo(TransactionDefinition.ISOLATION_REPEATABLE_READ);
    }
}
