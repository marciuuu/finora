package com.finora.application.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.finora.domain.finance.Category;
import com.finora.domain.finance.CategoryRepository;
import com.finora.domain.finance.CategoryType;
import com.finora.domain.finance.TransactionType;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ListCategoriesUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-04-12T12:00:00Z");

    @Test
    void listsAllSystemCategoriesWhenNoTypeFilterProvided() {
        CategoryRepository repository = mock(CategoryRepository.class);
        Category food = category("Alimentação", "alimentacao", CategoryType.EXPENSE);
        Category salary = category("Salário/Renda", "salario-renda", CategoryType.INCOME);
        when(repository.findSystemCategories()).thenReturn(List.of(food, salary));

        ListCategoriesUseCase useCase = new ListCategoriesUseCase(repository);
        List<Category> result = useCase.listAll();

        assertThat(result).containsExactly(food, salary);
        verify(repository).findSystemCategories();
    }

    @Test
    void listsCompatibleSystemCategoriesByTransactionType() {
        CategoryRepository repository = mock(CategoryRepository.class);
        Category food = category("Alimentação", "alimentacao", CategoryType.EXPENSE);
        Category other = category("Outros", "outros", CategoryType.BOTH);
        when(repository.findSystemCategoriesByTransactionType(TransactionType.EXPENSE))
                .thenReturn(List.of(food, other));

        ListCategoriesUseCase useCase = new ListCategoriesUseCase(repository);
        List<Category> result = useCase.listByType(TransactionType.EXPENSE);

        assertThat(result).containsExactly(food, other);
        verify(repository).findSystemCategoriesByTransactionType(TransactionType.EXPENSE);
    }

    @Test
    void rejectsNullTypeFilterWithoutQueryingRepository() {
        CategoryRepository repository = mock(CategoryRepository.class);
        ListCategoriesUseCase useCase = new ListCategoriesUseCase(repository);

        assertThatThrownBy(() -> useCase.listByType(null))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(repository);
    }

    private Category category(String name, String slug, CategoryType type) {
        return new Category(
                UUID.randomUUID(),
                null,
                name,
                slug,
                type,
                "tag",
                true,
                NOW,
                NOW
        );
    }
}
