package com.finora.application.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.finora.domain.finance.Category;
import com.finora.domain.finance.CategoryRepository;
import com.finora.domain.finance.CategoryType;
import com.finora.domain.finance.Money;
import com.finora.domain.finance.Transaction;
import com.finora.domain.finance.TransactionDate;
import com.finora.domain.finance.TransactionRepository;
import com.finora.domain.finance.TransactionType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GetTransactionUseCaseTest {

    private static final UUID USER_A = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID USER_B = UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");
    private static final UUID TX_ID = UUID.fromString("cccccccc-cccc-4ccc-8ccc-cccccccccccc");
    private static final UUID FOOD_CATEGORY_ID = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final Instant NOW = Instant.parse("2026-04-12T15:30:00Z");

    private TransactionRepository transactionRepository;
    private CategoryRepository categoryRepository;
    private GetTransactionUseCase useCase;

    @BeforeEach
    void setUp() {
        transactionRepository = mock(TransactionRepository.class);
        categoryRepository = mock(CategoryRepository.class);
        useCase = new GetTransactionUseCase(transactionRepository, categoryRepository);
    }

    @Test
    void returnsTransactionViewWhenOwnedByAuthenticatedUserAndActive() {
        Transaction tx = new Transaction(
                TX_ID,
                USER_A,
                FOOD_CATEGORY_ID,
                TransactionType.EXPENSE,
                Money.of("45.90"),
                TransactionDate.fromPersistence(LocalDate.of(2026, 4, 12)),
                "Almoço",
                NOW,
                NOW,
                null
        );
        Category category = new Category(
                FOOD_CATEGORY_ID, null, "Alimentação", "alimentacao",
                CategoryType.EXPENSE, "utensils", true, NOW, NOW
        );
        when(transactionRepository.findActiveByIdAndUserId(TX_ID, USER_A)).thenReturn(Optional.of(tx));
        when(categoryRepository.findByIdForUser(FOOD_CATEGORY_ID, USER_A)).thenReturn(Optional.of(category));

        TransactionView view = useCase.execute(USER_A, TX_ID);

        assertThat(view.id()).isEqualTo(TX_ID);
        assertThat(view.amount()).isEqualTo("45.90");
        assertThat(view.category().name()).isEqualTo("Alimentação");
    }

    @Test
    void throwsNotFoundWhenTransactionBelongsToAnotherUserOrIsDeleted() {
        when(transactionRepository.findActiveByIdAndUserId(TX_ID, USER_B)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(USER_B, TX_ID))
                .isInstanceOf(TransactionNotFoundException.class);
    }

    @Test
    void throwsIllegalStateWhenPersistedTransactionReferencesMissingCategory() {
        Transaction tx = new Transaction(
                TX_ID,
                USER_A,
                FOOD_CATEGORY_ID,
                TransactionType.EXPENSE,
                Money.of("45.90"),
                TransactionDate.fromPersistence(LocalDate.of(2026, 4, 12)),
                "Almoço",
                NOW,
                NOW,
                null
        );
        when(transactionRepository.findActiveByIdAndUserId(TX_ID, USER_A)).thenReturn(Optional.of(tx));
        when(categoryRepository.findByIdForUser(FOOD_CATEGORY_ID, USER_A)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(USER_A, TX_ID))
                .isInstanceOf(IllegalStateException.class);
    }
}
