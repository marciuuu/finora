package com.finora.application.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.finora.domain.finance.Category;
import com.finora.domain.finance.CategoryRepository;
import com.finora.domain.finance.CategoryType;
import com.finora.domain.finance.Money;
import com.finora.domain.finance.Transaction;
import com.finora.domain.finance.TransactionDate;
import com.finora.domain.finance.TransactionPage;
import com.finora.domain.finance.TransactionRepository;
import com.finora.domain.finance.TransactionSearchCriteria;
import com.finora.domain.finance.TransactionType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ListTransactionsUseCaseTest {

    private static final UUID USER_ID = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID FOOD_CATEGORY_ID = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final Instant NOW = Instant.parse("2026-04-12T15:30:00Z");

    private TransactionRepository transactionRepository;
    private CategoryRepository categoryRepository;
    private ListTransactionsUseCase useCase;

    @BeforeEach
    void setUp() {
        transactionRepository = mock(TransactionRepository.class);
        categoryRepository = mock(CategoryRepository.class);
        useCase = new ListTransactionsUseCase(transactionRepository, categoryRepository);
    }

    @Test
    void listsActiveTransactionsWithDefaultPaginationAndBatchCategoryLookup() {
        Transaction tx = sampleTransaction(UUID.randomUUID(), LocalDate.of(2026, 4, 12));
        Category food = foodCategory();
        when(transactionRepository.findActivePage(any()))
                .thenReturn(TransactionPage.of(List.of(tx), 0, 20, 1));
        when(categoryRepository.findByIdsForUser(Set.of(FOOD_CATEGORY_ID), USER_ID))
                .thenReturn(List.of(food));

        TransactionPageView result = useCase.execute(
                new ListTransactionsQuery(USER_ID, null, null, null, null, null, null)
        );

        ArgumentCaptor<TransactionSearchCriteria> captor = ArgumentCaptor.forClass(TransactionSearchCriteria.class);
        verify(transactionRepository).findActivePage(captor.capture());
        TransactionSearchCriteria criteria = captor.getValue();
        assertThat(criteria.userId()).isEqualTo(USER_ID);
        assertThat(criteria.page()).isEqualTo(0);
        assertThat(criteria.size()).isEqualTo(20);
        assertThat(criteria.from()).isNull();
        assertThat(criteria.to()).isNull();
        assertThat(criteria.categoryId()).isNull();
        assertThat(criteria.type()).isNull();

        assertThat(result.items()).hasSize(1);
        assertThat(result.items().getFirst().id()).isEqualTo(tx.id());
        assertThat(result.items().getFirst().category().name()).isEqualTo("Alimentação");
        assertThat(result.page()).isEqualTo(0);
        assertThat(result.size()).isEqualTo(20);
        assertThat(result.totalElements()).isEqualTo(1);
        assertThat(result.totalPages()).isEqualTo(1);
    }

    @Test
    void skipsCategoryLookupWhenPageIsEmpty() {
        when(transactionRepository.findActivePage(any()))
                .thenReturn(TransactionPage.of(List.of(), 0, 20, 0));

        TransactionPageView result = useCase.execute(
                new ListTransactionsQuery(USER_ID, "2026-04-01", "2026-04-30", FOOD_CATEGORY_ID.toString(), "EXPENSE", 0, 10)
        );

        assertThat(result.items()).isEmpty();
        assertThat(result.totalElements()).isZero();
        assertThat(result.totalPages()).isZero();
        verify(categoryRepository, never()).findByIdsForUser(any(), eq(USER_ID));
    }

    @Test
    void rejectsSizeGreaterThan50OrLessThan1AndNegativePage() {
        assertThatThrownBy(() -> useCase.execute(
                new ListTransactionsQuery(USER_ID, null, null, null, null, -1, 51)
        ))
                .isInstanceOf(TransactionValidationException.class)
                .satisfies(ex -> {
                    TransactionValidationException validation = (TransactionValidationException) ex;
                    assertThat(validation.errors()).extracting(ValidationFailure::field)
                            .containsExactlyInAnyOrder("page", "size");
                });

        assertThatThrownBy(() -> useCase.execute(
                new ListTransactionsQuery(USER_ID, null, null, null, null, 0, 0)
        ))
                .isInstanceOf(TransactionValidationException.class)
                .satisfies(ex -> {
                    TransactionValidationException validation = (TransactionValidationException) ex;
                    assertThat(validation.errors()).extracting(ValidationFailure::field)
                            .containsExactly("size");
                });
    }

    @Test
    void rejectsFromAfterToAndInvalidFilterFormats() {
        assertThatThrownBy(() -> useCase.execute(
                new ListTransactionsQuery(USER_ID, "2026-04-20", "2026-04-10", "not-a-uuid", "INVALID", 0, 20)
        ))
                .isInstanceOf(TransactionValidationException.class)
                .satisfies(ex -> {
                    TransactionValidationException validation = (TransactionValidationException) ex;
                    assertThat(validation.errors()).extracting(ValidationFailure::field)
                            .containsExactlyInAnyOrder("from", "categoryId", "type");
                });
    }

    @Test
    void rejectsInvalidDateFormatInFromOrTo() {
        assertThatThrownBy(() -> useCase.execute(
                new ListTransactionsQuery(USER_ID, "2026/04/01", "invalid", null, null, 0, 20)
        ))
                .isInstanceOf(TransactionValidationException.class)
                .satisfies(ex -> {
                    TransactionValidationException validation = (TransactionValidationException) ex;
                    assertThat(validation.errors()).extracting(ValidationFailure::field)
                            .containsExactlyInAnyOrder("from", "to");
                });
    }

    @Test
    void acceptsBoundaryPaginationSizesEqualFromToAndTrimmedBlankFilters() {
        when(transactionRepository.findActivePage(any()))
                .thenReturn(TransactionPage.of(List.of(), 0, 1, 0))
                .thenReturn(TransactionPage.of(List.of(), 0, 50, 0));

        useCase.execute(new ListTransactionsQuery(
                USER_ID, " 2026-04-12 ", " 2026-04-12 ", "   ", "  INCOME ", 0, 1
        ));
        useCase.execute(new ListTransactionsQuery(
                USER_ID, "   ", null, " " + FOOD_CATEGORY_ID + " ", "   ", 0, 50
        ));

        ArgumentCaptor<TransactionSearchCriteria> captor = ArgumentCaptor.forClass(TransactionSearchCriteria.class);
        verify(transactionRepository, org.mockito.Mockito.times(2)).findActivePage(captor.capture());

        TransactionSearchCriteria first = captor.getAllValues().get(0);
        assertThat(first.from()).isEqualTo(LocalDate.of(2026, 4, 12));
        assertThat(first.to()).isEqualTo(LocalDate.of(2026, 4, 12));
        assertThat(first.categoryId()).isNull();
        assertThat(first.type()).isEqualTo(TransactionType.INCOME);
        assertThat(first.size()).isEqualTo(1);

        TransactionSearchCriteria second = captor.getAllValues().get(1);
        assertThat(second.from()).isNull();
        assertThat(second.to()).isNull();
        assertThat(second.categoryId()).isEqualTo(FOOD_CATEGORY_ID);
        assertThat(second.type()).isNull();
        assertThat(second.size()).isEqualTo(50);
    }

    @Test
    void rejectsLowercaseOrUnsupportedTransactionTypeFilter() {
        assertThatThrownBy(() -> useCase.execute(
                new ListTransactionsQuery(USER_ID, null, null, null, "expense", 0, 20)
        ))
                .isInstanceOf(TransactionValidationException.class)
                .satisfies(ex -> assertThat(((TransactionValidationException) ex).errors())
                        .extracting(ValidationFailure::field)
                        .containsExactly("type"));

        assertThatThrownBy(() -> useCase.execute(
                new ListTransactionsQuery(USER_ID, null, null, null, "BOTH", 0, 20)
        ))
                .isInstanceOf(TransactionValidationException.class)
                .satisfies(ex -> assertThat(((TransactionValidationException) ex).errors())
                        .extracting(ValidationFailure::field)
                        .containsExactly("type"));
    }

    @Test
    void throwsIllegalStateWhenBatchCategoryLookupMissesReferencedCategory() {
        Transaction tx = sampleTransaction(UUID.randomUUID(), LocalDate.of(2026, 4, 12));
        when(transactionRepository.findActivePage(any()))
                .thenReturn(TransactionPage.of(List.of(tx), 0, 20, 1));
        when(categoryRepository.findByIdsForUser(Set.of(FOOD_CATEGORY_ID), USER_ID))
                .thenReturn(List.of());

        assertThatThrownBy(() -> useCase.execute(
                new ListTransactionsQuery(USER_ID, null, null, null, null, 0, 20)
        )).isInstanceOf(IllegalStateException.class);
    }

    private static Transaction sampleTransaction(UUID id, LocalDate date) {
        return new Transaction(
                id,
                USER_ID,
                FOOD_CATEGORY_ID,
                TransactionType.EXPENSE,
                Money.of("45.90"),
                TransactionDate.fromPersistence(date),
                "Almoço",
                NOW,
                NOW,
                null
        );
    }

    private static Category foodCategory() {
        return new Category(
                FOOD_CATEGORY_ID,
                null,
                "Alimentação",
                "alimentacao",
                CategoryType.EXPENSE,
                "utensils",
                true,
                NOW,
                NOW
        );
    }
}
