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
import com.finora.domain.finance.IncompatibleCategoryTypeException;
import com.finora.domain.finance.Money;
import com.finora.domain.finance.Transaction;
import com.finora.domain.finance.TransactionDate;
import com.finora.domain.finance.TransactionRepository;
import com.finora.domain.finance.TransactionType;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class UpdateTransactionUseCaseTest {

    private static final UUID USER_A = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID USER_B = UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");
    private static final UUID TX_ID = UUID.fromString("cccccccc-cccc-4ccc-8ccc-cccccccccccc");
    private static final UUID FOOD_CATEGORY_ID = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID SALARY_CATEGORY_ID = UUID.fromString("10000000-0000-4000-8000-000000000007");
    private static final Instant CREATED_AT = Instant.parse("2026-04-10T10:00:00Z");
    private static final Instant UPDATED_AT = Instant.parse("2026-04-12T15:30:00Z");

    private TransactionRepository transactionRepository;
    private CategoryRepository categoryRepository;
    private UpdateTransactionUseCase useCase;

    @BeforeEach
    void setUp() {
        transactionRepository = mock(TransactionRepository.class);
        categoryRepository = mock(CategoryRepository.class);
        useCase = new UpdateTransactionUseCase(
                transactionRepository,
                categoryRepository,
                Clock.fixed(UPDATED_AT, ZoneOffset.UTC)
        );
    }

    @Test
    void updatesProvidedFieldsAndPreservesOmittedFields() {
        Transaction existing = existingExpense();
        Category food = foodCategory();
        when(transactionRepository.findActiveByIdAndUserIdForUpdate(TX_ID, USER_A)).thenReturn(Optional.of(existing));
        when(categoryRepository.findByIdForUser(FOOD_CATEGORY_ID, USER_A)).thenReturn(Optional.of(food));
        when(transactionRepository.updateActive(any(), eq(CREATED_AT))).thenReturn(true);

        UpdateTransactionCommand command = new UpdateTransactionCommand(
                USER_A,
                TX_ID,
                FieldPatch.absent(),
                FieldPatch.of("89.90"),
                FieldPatch.absent(),
                FieldPatch.absent(),
                FieldPatch.of("Jantar atualizado")
        );

        TransactionView result = useCase.execute(command);

        assertThat(result.id()).isEqualTo(TX_ID);
        assertThat(result.type()).isEqualTo(TransactionType.EXPENSE);
        assertThat(result.amount()).isEqualTo("89.90");
        assertThat(result.category().id()).isEqualTo(FOOD_CATEGORY_ID);
        assertThat(result.occurredAt()).isEqualTo(LocalDate.of(2026, 4, 10));
        assertThat(result.description()).isEqualTo("Jantar atualizado");
        assertThat(result.createdAt()).isEqualTo(CREATED_AT);
        assertThat(result.updatedAt()).isEqualTo(UPDATED_AT);
        verify(transactionRepository).updateActive(any(), eq(CREATED_AT));
    }

    @Test
    void clearsDescriptionWhenExplicitlyProvidedAsNullOrBlank() {
        Transaction existing = existingExpense();
        when(transactionRepository.findActiveByIdAndUserIdForUpdate(TX_ID, USER_A)).thenReturn(Optional.of(existing));
        when(categoryRepository.findByIdForUser(FOOD_CATEGORY_ID, USER_A)).thenReturn(Optional.of(foodCategory()));
        when(transactionRepository.updateActive(any(), eq(CREATED_AT))).thenReturn(true);

        UpdateTransactionCommand command = new UpdateTransactionCommand(
                USER_A,
                TX_ID,
                FieldPatch.absent(),
                FieldPatch.absent(),
                FieldPatch.absent(),
                FieldPatch.absent(),
                FieldPatch.of(null)
        );

        TransactionView result = useCase.execute(command);

        assertThat(result.description()).isNull();
    }

    @Test
    void throwsNotFoundWhenAnotherUserAttemptsToUpdateTransaction() {
        when(transactionRepository.findActiveByIdAndUserIdForUpdate(TX_ID, USER_B)).thenReturn(Optional.empty());

        UpdateTransactionCommand command = new UpdateTransactionCommand(
                USER_B,
                TX_ID,
                FieldPatch.absent(),
                FieldPatch.of("99.90"),
                FieldPatch.absent(),
                FieldPatch.absent(),
                FieldPatch.absent()
        );

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(TransactionNotFoundException.class);
        verify(transactionRepository, never()).updateActive(any(), any());
    }

    @Test
    void rejectsIncompatibleCategoryWhenChangingTypeWithoutCompatibleCategory() {
        Transaction existing = existingExpense();
        when(transactionRepository.findActiveByIdAndUserIdForUpdate(TX_ID, USER_A)).thenReturn(Optional.of(existing));
        when(categoryRepository.findByIdForUser(FOOD_CATEGORY_ID, USER_A)).thenReturn(Optional.of(foodCategory()));

        UpdateTransactionCommand command = new UpdateTransactionCommand(
                USER_A,
                TX_ID,
                FieldPatch.of("INCOME"),
                FieldPatch.absent(),
                FieldPatch.absent(),
                FieldPatch.absent(),
                FieldPatch.absent()
        );

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(IncompatibleCategoryTypeException.class);
        verify(transactionRepository, never()).updateActive(any(), any());
    }

    @Test
    void rejectsInvalidAmountDateAndDescriptionWithExactSpecMessages() {
        Transaction existing = existingExpense();
        when(transactionRepository.findActiveByIdAndUserIdForUpdate(TX_ID, USER_A)).thenReturn(Optional.of(existing));

        UpdateTransactionCommand command = new UpdateTransactionCommand(
                USER_A,
                TX_ID,
                FieldPatch.absent(),
                FieldPatch.of("0"),
                FieldPatch.absent(),
                FieldPatch.of("2026-04-20"),
                FieldPatch.of("a".repeat(201))
        );

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(TransactionValidationException.class)
                .satisfies(ex -> {
                    TransactionValidationException validation = (TransactionValidationException) ex;
                    assertThat(validation.errors()).containsExactlyInAnyOrder(
                            new ValidationFailure("amount", "Informe um valor maior que zero."),
                            new ValidationFailure("occurredAt", "Verifique a data informada."),
                            new ValidationFailure("description", "A descrição deve ter no máximo 200 caracteres.")
                    );
                });
        verify(transactionRepository, never()).updateActive(any(), any());
    }

    @Test
    void throwsNotFoundWhenConcurrentSoftDeletePreventsUpdate() {
        Transaction existing = existingExpense();
        when(transactionRepository.findActiveByIdAndUserIdForUpdate(TX_ID, USER_A)).thenReturn(Optional.of(existing));
        when(categoryRepository.findByIdForUser(SALARY_CATEGORY_ID, USER_A)).thenReturn(Optional.of(salaryCategory()));
        when(transactionRepository.updateActive(any(), eq(CREATED_AT))).thenReturn(false);

        UpdateTransactionCommand command = new UpdateTransactionCommand(
                USER_A,
                TX_ID,
                FieldPatch.of("INCOME"),
                FieldPatch.of("1000.00"),
                FieldPatch.of(SALARY_CATEGORY_ID.toString()),
                FieldPatch.absent(),
                FieldPatch.absent()
        );

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(TransactionNotFoundException.class);
    }

    @Test
    void clearsDescriptionWhenBlankAndAcceptsExact200CharBoundary() {
        Transaction existing = existingExpense();
        when(transactionRepository.findActiveByIdAndUserIdForUpdate(TX_ID, USER_A)).thenReturn(Optional.of(existing));
        when(categoryRepository.findByIdForUser(FOOD_CATEGORY_ID, USER_A)).thenReturn(Optional.of(foodCategory()));
        when(transactionRepository.updateActive(any(), eq(CREATED_AT))).thenReturn(true);

        TransactionView cleared = useCase.execute(new UpdateTransactionCommand(
                USER_A, TX_ID, FieldPatch.absent(), FieldPatch.absent(),
                FieldPatch.absent(), FieldPatch.absent(), FieldPatch.of("   ")
        ));
        assertThat(cleared.description()).isNull();

        String maxDescription = "x".repeat(200);
        TransactionView maxed = useCase.execute(new UpdateTransactionCommand(
                USER_A, TX_ID, FieldPatch.absent(), FieldPatch.absent(),
                FieldPatch.absent(), FieldPatch.absent(), FieldPatch.of("  " + maxDescription + "  ")
        ));
        assertThat(maxed.description()).isEqualTo(maxDescription);
    }

    @Test
    void preservesAllExistingFieldsWhenEmptyPatchIsSubmitted() {
        Transaction existing = existingExpense();
        when(transactionRepository.findActiveByIdAndUserIdForUpdate(TX_ID, USER_A)).thenReturn(Optional.of(existing));
        when(categoryRepository.findByIdForUser(FOOD_CATEGORY_ID, USER_A)).thenReturn(Optional.of(foodCategory()));
        when(transactionRepository.updateActive(any(), eq(CREATED_AT))).thenReturn(true);

        TransactionView result = useCase.execute(new UpdateTransactionCommand(
                USER_A, TX_ID, FieldPatch.absent(), FieldPatch.absent(),
                FieldPatch.absent(), FieldPatch.absent(), FieldPatch.absent()
        ));

        assertThat(result.type()).isEqualTo(TransactionType.EXPENSE);
        assertThat(result.amount()).isEqualTo("45.90");
        assertThat(result.category().id()).isEqualTo(FOOD_CATEGORY_ID);
        assertThat(result.occurredAt()).isEqualTo(LocalDate.of(2026, 4, 10));
        assertThat(result.description()).isEqualTo("Almoço");
        assertThat(result.updatedAt()).isEqualTo(UPDATED_AT);
    }

    @Test
    void rejectsExplicitNullForRequiredFieldsAndUnaccessibleCategory() {
        Transaction existing = existingExpense();
        when(transactionRepository.findActiveByIdAndUserIdForUpdate(TX_ID, USER_A)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> useCase.execute(new UpdateTransactionCommand(
                USER_A, TX_ID, FieldPatch.of(null), FieldPatch.of(null),
                FieldPatch.of(null), FieldPatch.of(null), FieldPatch.absent()
        )))
                .isInstanceOf(TransactionValidationException.class)
                .satisfies(ex -> assertThat(((TransactionValidationException) ex).errors())
                        .containsExactlyInAnyOrder(
                                new ValidationFailure("type", "Selecione o tipo da transação."),
                                new ValidationFailure("amount", "Informe um valor maior que zero."),
                                new ValidationFailure("categoryId", "Selecione uma categoria."),
                                new ValidationFailure("occurredAt", "Verifique a data informada.")
                        ));

        UUID foreignCategoryId = UUID.randomUUID();
        when(categoryRepository.findByIdForUser(foreignCategoryId, USER_A)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(new UpdateTransactionCommand(
                USER_A, TX_ID, FieldPatch.absent(), FieldPatch.absent(),
                FieldPatch.of(foreignCategoryId.toString()), FieldPatch.absent(), FieldPatch.absent()
        )))
                .isInstanceOf(TransactionValidationException.class)
                .satisfies(ex -> assertThat(((TransactionValidationException) ex).errors())
                        .containsExactly(new ValidationFailure("categoryId", "Selecione uma categoria.")));

        verify(transactionRepository, never()).updateActive(any(), any());
    }

    private static Transaction existingExpense() {
        return new Transaction(
                TX_ID,
                USER_A,
                FOOD_CATEGORY_ID,
                TransactionType.EXPENSE,
                Money.of("45.90"),
                TransactionDate.fromPersistence(LocalDate.of(2026, 4, 10)),
                "Almoço",
                CREATED_AT,
                CREATED_AT,
                null
        );
    }

    private static Category foodCategory() {
        return new Category(
                FOOD_CATEGORY_ID, null, "Alimentação", "alimentacao",
                CategoryType.EXPENSE, "utensils", true, CREATED_AT, CREATED_AT
        );
    }

    private static Category salaryCategory() {
        return new Category(
                SALARY_CATEGORY_ID, null, "Salário/Renda", "salario-renda",
                CategoryType.INCOME, "wallet", true, CREATED_AT, CREATED_AT
        );
    }
}
