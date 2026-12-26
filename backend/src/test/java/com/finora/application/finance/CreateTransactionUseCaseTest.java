package com.finora.application.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.finora.domain.finance.Category;
import com.finora.domain.finance.CategoryRepository;
import com.finora.domain.finance.CategoryType;
import com.finora.domain.finance.IncompatibleCategoryTypeException;
import com.finora.domain.finance.Transaction;
import com.finora.domain.finance.TransactionRepository;
import com.finora.domain.finance.TransactionType;
import com.finora.domain.idempotency.IdempotencyRecord;
import com.finora.domain.idempotency.IdempotencyRepository;
import com.finora.domain.idempotency.IdempotencyStatus;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.support.TransactionOperations;

class CreateTransactionUseCaseTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-04-12T15:30:00Z");
    private static final UUID USER_ID = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID FOOD_CATEGORY_ID = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID SALARY_CATEGORY_ID = UUID.fromString("10000000-0000-4000-8000-000000000007");

    private TransactionRepository transactionRepository;
    private CategoryRepository categoryRepository;
    private IdempotencyRepository idempotencyRepository;
    private ObjectMapper objectMapper;
    private CreateTransactionUseCase useCase;

    @BeforeEach
    void setUp() {
        transactionRepository = mock(TransactionRepository.class);
        categoryRepository = mock(CategoryRepository.class);
        idempotencyRepository = mock(IdempotencyRepository.class);
        objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        Clock fixedClock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);

        useCase = new CreateTransactionUseCase(
                transactionRepository,
                categoryRepository,
                idempotencyRepository,
                TransactionOperations.withoutTransaction(),
                objectMapper,
                fixedClock
        );
    }

    @Test
    void createsTransactionSavesAndCompletesIdempotencyRecord() {
        UUID idemKey = UUID.randomUUID();
        Category food = systemCategory(FOOD_CATEGORY_ID, "Alimentação", "alimentacao", CategoryType.EXPENSE, "utensils");

        ArgumentCaptor<IdempotencyRecord> reservedCaptor = ArgumentCaptor.forClass(IdempotencyRecord.class);
        when(idempotencyRepository.tryReserve(reservedCaptor.capture(), eq(FIXED_NOW))).thenReturn(true);
        when(categoryRepository.findByIdForUser(FOOD_CATEGORY_ID, USER_ID)).thenReturn(Optional.of(food));
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(idempotencyRepository.markCompleted(any(UUID.class), any(IdempotencyRecord.class))).thenReturn(true);

        CreateTransactionCommand command = new CreateTransactionCommand(
                USER_ID,
                idemKey.toString(),
                "EXPENSE",
                "45.90",
                FOOD_CATEGORY_ID.toString(),
                "2026-04-12",
                "Almoço"
        );

        CreateTransactionResult result = useCase.execute(command);

        assertThat(result.replayed()).isFalse();
        assertThat(result.transaction().type()).isEqualTo(TransactionType.EXPENSE);
        assertThat(result.transaction().amount()).isEqualTo("45.90");
        assertThat(result.transaction().currency()).isEqualTo("BRL");
        assertThat(result.transaction().category().id()).isEqualTo(FOOD_CATEGORY_ID);
        assertThat(result.transaction().category().name()).isEqualTo("Alimentação");
        assertThat(result.transaction().occurredAt()).isEqualTo(LocalDate.of(2026, 4, 12));
        assertThat(result.transaction().description()).isEqualTo("Almoço");

        assertThat(reservedCaptor.getValue().expiresAt()).isEqualTo(FIXED_NOW.plusSeconds(60));

        ArgumentCaptor<IdempotencyRecord> completedCaptor = ArgumentCaptor.forClass(IdempotencyRecord.class);
        verify(idempotencyRepository).markCompleted(eq(reservedCaptor.getValue().id()), completedCaptor.capture());
        assertThat(completedCaptor.getValue().status()).isEqualTo(IdempotencyStatus.COMPLETED);
        assertThat(completedCaptor.getValue().responseStatus()).isEqualTo(201);
        assertThat(completedCaptor.getValue().expiresAt()).isEqualTo(FIXED_NOW.plus(Duration.ofHours(24)));
        verify(idempotencyRepository, never()).releaseInProgress(any(), any(), any());
    }

    @Test
    void replaysCompletedTransactionWhenKeyAndPayloadMatch() throws Exception {
        UUID idemKey = UUID.randomUUID();
        UUID originalTxId = UUID.randomUUID();
        CreateTransactionCommand command = new CreateTransactionCommand(
                USER_ID,
                idemKey.toString(),
                "EXPENSE",
                "45.90",
                FOOD_CATEGORY_ID.toString(),
                "2026-04-12",
                "Almoço"
        );

        TransactionView storedView = new TransactionView(
                originalTxId,
                TransactionType.EXPENSE,
                "45.90",
                "BRL",
                new TransactionCategoryView(FOOD_CATEGORY_ID, "Alimentação", "utensils"),
                LocalDate.of(2026, 4, 12),
                "Almoço",
                FIXED_NOW,
                FIXED_NOW
        );
        String storedBody = objectMapper.writeValueAsString(storedView);

        ArgumentCaptor<IdempotencyRecord> reserveCaptor = ArgumentCaptor.forClass(IdempotencyRecord.class);
        when(idempotencyRepository.tryReserve(reserveCaptor.capture(), eq(FIXED_NOW))).thenReturn(false);
        when(idempotencyRepository.findByUserIdAndKey(USER_ID, idemKey)).thenAnswer(inv -> {
            String computedHash = reserveCaptor.getValue().requestHash();
            return Optional.of(new IdempotencyRecord(
                    UUID.randomUUID(),
                    USER_ID,
                    idemKey,
                    computedHash,
                    IdempotencyStatus.COMPLETED,
                    201,
                    storedBody,
                    FIXED_NOW.plus(Duration.ofHours(24)),
                    FIXED_NOW,
                    FIXED_NOW
            ));
        });

        CreateTransactionResult result = useCase.execute(command);

        assertThat(result.replayed()).isTrue();
        assertThat(result.transaction().id()).isEqualTo(originalTxId);
        verify(transactionRepository, never()).save(any());
    }

    @Test
    void throws409ConflictWhenIdempotencyKeyIsInProgress() {
        UUID idemKey = UUID.randomUUID();
        CreateTransactionCommand command = new CreateTransactionCommand(
                USER_ID,
                idemKey.toString(),
                "EXPENSE",
                "45.90",
                FOOD_CATEGORY_ID.toString(),
                "2026-04-12",
                "Almoço"
        );

        when(idempotencyRepository.tryReserve(any(), eq(FIXED_NOW))).thenReturn(false);
        when(idempotencyRepository.findByUserIdAndKey(USER_ID, idemKey)).thenReturn(Optional.of(
                new IdempotencyRecord(
                        UUID.randomUUID(),
                        USER_ID,
                        idemKey,
                        "a".repeat(64),
                        IdempotencyStatus.IN_PROGRESS,
                        null,
                        null,
                        FIXED_NOW.plus(Duration.ofHours(24)),
                        FIXED_NOW,
                        FIXED_NOW
                )
        ));

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(IdempotencyConflictException.class)
                .extracting("code")
                .isEqualTo(IdempotencyConflictException.CODE_IN_PROGRESS);
    }

    @Test
    void throws409ConflictWhenCompletedKeyReusedWithDifferentPayload() {
        UUID idemKey = UUID.randomUUID();
        CreateTransactionCommand command = new CreateTransactionCommand(
                USER_ID,
                idemKey.toString(),
                "EXPENSE",
                "99.90",
                FOOD_CATEGORY_ID.toString(),
                "2026-04-12",
                "Outro valor"
        );

        when(idempotencyRepository.tryReserve(any(), eq(FIXED_NOW))).thenReturn(false);
        when(idempotencyRepository.findByUserIdAndKey(USER_ID, idemKey)).thenReturn(Optional.of(
                new IdempotencyRecord(
                        UUID.randomUUID(),
                        USER_ID,
                        idemKey,
                        "f".repeat(64),
                        IdempotencyStatus.COMPLETED,
                        201,
                        "{\"id\":\"old\"}",
                        FIXED_NOW.plus(Duration.ofHours(24)),
                        FIXED_NOW,
                        FIXED_NOW
                )
        ));

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(IdempotencyConflictException.class)
                .extracting("code")
                .isEqualTo(IdempotencyConflictException.CODE_DIFFERENT_PAYLOAD);
    }

    @Test
    void releasesIdempotencyKeyOnValidationErrorAndReturnsSpecMessages() {
        UUID idemKey = UUID.randomUUID();
        ArgumentCaptor<IdempotencyRecord> reservedCaptor = ArgumentCaptor.forClass(IdempotencyRecord.class);
        when(idempotencyRepository.tryReserve(reservedCaptor.capture(), eq(FIXED_NOW))).thenReturn(true);

        CreateTransactionCommand invalidCommand = new CreateTransactionCommand(
                USER_ID,
                idemKey.toString(),
                "EXPENSE",
                "0",
                "",
                "2026-04-20",
                "a".repeat(201)
        );

        assertThatThrownBy(() -> useCase.execute(invalidCommand))
                .isInstanceOf(TransactionValidationException.class)
                .satisfies(ex -> {
                    TransactionValidationException validationEx = (TransactionValidationException) ex;
                    assertThat(validationEx.errors()).containsExactlyInAnyOrder(
                            new ValidationFailure("amount", "Informe um valor maior que zero."),
                            new ValidationFailure("categoryId", "Selecione uma categoria."),
                            new ValidationFailure("occurredAt", "Verifique a data informada."),
                            new ValidationFailure("description", "A descrição deve ter no máximo 200 caracteres.")
                    );
                });

        verify(idempotencyRepository).releaseInProgress(reservedCaptor.getValue().id(), USER_ID, idemKey);
        verify(transactionRepository, never()).save(any());
    }

    @Test
    void releasesIdempotencyKeyWhenCategoryDoesNotExist() {
        UUID idemKey = UUID.randomUUID();
        UUID missingCategoryId = UUID.randomUUID();
        ArgumentCaptor<IdempotencyRecord> reservedCaptor = ArgumentCaptor.forClass(IdempotencyRecord.class);
        when(idempotencyRepository.tryReserve(reservedCaptor.capture(), eq(FIXED_NOW))).thenReturn(true);
        when(categoryRepository.findByIdForUser(missingCategoryId, USER_ID)).thenReturn(Optional.empty());

        CreateTransactionCommand command = new CreateTransactionCommand(
                USER_ID,
                idemKey.toString(),
                "EXPENSE",
                "20.00",
                missingCategoryId.toString(),
                "2026-04-12",
                null
        );

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(TransactionValidationException.class)
                .satisfies(ex -> {
                    TransactionValidationException validationEx = (TransactionValidationException) ex;
                    assertThat(validationEx.errors()).containsExactly(
                            new ValidationFailure("categoryId", "Selecione uma categoria.")
                    );
                });

        verify(idempotencyRepository).releaseInProgress(reservedCaptor.getValue().id(), USER_ID, idemKey);
    }

    @Test
    void releasesIdempotencyKeyWhenCategoryIsIncompatibleWithTransactionType() {
        UUID idemKey = UUID.randomUUID();
        Category salary = systemCategory(SALARY_CATEGORY_ID, "Salário/Renda", "salario-renda", CategoryType.INCOME, "wallet");

        ArgumentCaptor<IdempotencyRecord> reservedCaptor = ArgumentCaptor.forClass(IdempotencyRecord.class);
        when(idempotencyRepository.tryReserve(reservedCaptor.capture(), eq(FIXED_NOW))).thenReturn(true);
        when(categoryRepository.findByIdForUser(SALARY_CATEGORY_ID, USER_ID)).thenReturn(Optional.of(salary));

        CreateTransactionCommand command = new CreateTransactionCommand(
                USER_ID,
                idemKey.toString(),
                "EXPENSE",
                "50.00",
                SALARY_CATEGORY_ID.toString(),
                "2026-04-12",
                null
        );

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(IncompatibleCategoryTypeException.class);

        verify(idempotencyRepository).releaseInProgress(reservedCaptor.getValue().id(), USER_ID, idemKey);
        verify(transactionRepository, never()).save(any());
    }

    @Test
    void releasesIdempotencyKeyWhenPersistenceFails() {
        UUID idemKey = UUID.randomUUID();
        Category food = systemCategory(FOOD_CATEGORY_ID, "Alimentação", "alimentacao", CategoryType.EXPENSE, "utensils");

        ArgumentCaptor<IdempotencyRecord> reservedCaptor = ArgumentCaptor.forClass(IdempotencyRecord.class);
        when(idempotencyRepository.tryReserve(reservedCaptor.capture(), eq(FIXED_NOW))).thenReturn(true);
        when(categoryRepository.findByIdForUser(FOOD_CATEGORY_ID, USER_ID)).thenReturn(Optional.of(food));
        when(transactionRepository.save(any())).thenThrow(new RuntimeException("DB connection lost"));

        CreateTransactionCommand command = new CreateTransactionCommand(
                USER_ID,
                idemKey.toString(),
                "EXPENSE",
                "10.00",
                FOOD_CATEGORY_ID.toString(),
                "2026-04-12",
                null
        );

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(RuntimeException.class);

        verify(idempotencyRepository).releaseInProgress(reservedCaptor.getValue().id(), USER_ID, idemKey);
    }

    @Test
    void releasesIdempotencyKeyByReservationIdEvenWhenFatalErrorIsThrown() {
        UUID idemKey = UUID.randomUUID();
        Category food = systemCategory(FOOD_CATEGORY_ID, "Alimentação", "alimentacao", CategoryType.EXPENSE, "utensils");

        ArgumentCaptor<IdempotencyRecord> reservedCaptor = ArgumentCaptor.forClass(IdempotencyRecord.class);
        when(idempotencyRepository.tryReserve(reservedCaptor.capture(), eq(FIXED_NOW))).thenReturn(true);
        when(categoryRepository.findByIdForUser(FOOD_CATEGORY_ID, USER_ID)).thenReturn(Optional.of(food));
        when(transactionRepository.save(any())).thenThrow(new AssertionError("Simulated JVM error"));

        CreateTransactionCommand command = new CreateTransactionCommand(
                USER_ID,
                idemKey.toString(),
                "EXPENSE",
                "10.00",
                FOOD_CATEGORY_ID.toString(),
                "2026-04-12",
                null
        );

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(AssertionError.class);

        verify(idempotencyRepository).releaseInProgress(reservedCaptor.getValue().id(), USER_ID, idemKey);
    }

    @Test
    void throwsConflictInsideTransactionWhenMarkCompletedUpdatesZeroRowsBecauseReservationWasReplaced() {
        UUID idemKey = UUID.randomUUID();
        Category food = systemCategory(FOOD_CATEGORY_ID, "Alimentação", "alimentacao", CategoryType.EXPENSE, "utensils");

        ArgumentCaptor<IdempotencyRecord> reservedCaptor = ArgumentCaptor.forClass(IdempotencyRecord.class);
        when(idempotencyRepository.tryReserve(reservedCaptor.capture(), eq(FIXED_NOW))).thenReturn(true);
        when(categoryRepository.findByIdForUser(FOOD_CATEGORY_ID, USER_ID)).thenReturn(Optional.of(food));
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(idempotencyRepository.markCompleted(any(UUID.class), any(IdempotencyRecord.class))).thenReturn(false);

        CreateTransactionCommand command = new CreateTransactionCommand(
                USER_ID,
                idemKey.toString(),
                "EXPENSE",
                "45.90",
                FOOD_CATEGORY_ID.toString(),
                "2026-04-12",
                "Almoço"
        );

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(IdempotencyConflictException.class)
                .extracting("code")
                .isEqualTo(IdempotencyConflictException.CODE_IN_PROGRESS);

        verify(idempotencyRepository).markCompleted(eq(reservedCaptor.getValue().id()), any(IdempotencyRecord.class));
        verify(idempotencyRepository).releaseInProgress(reservedCaptor.getValue().id(), USER_ID, idemKey);
    }

    @Test
    void rejectsNullTransactionOperationsWithoutSilentFallback() {
        assertThatThrownBy(() -> new CreateTransactionUseCase(
                transactionRepository,
                categoryRepository,
                idempotencyRepository,
                null,
                objectMapper
        )).isInstanceOf(NullPointerException.class)
                .hasMessageContaining("transactionOperations");
    }

    @Test
    void rejectsInvalidIdempotencyKeyWithoutTouchingRepository() {
        CreateTransactionCommand command = new CreateTransactionCommand(
                USER_ID,
                "not-a-uuid-v4",
                "EXPENSE",
                "10.00",
                FOOD_CATEGORY_ID.toString(),
                "2026-04-12",
                null
        );

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(InvalidIdempotencyKeyException.class);

        verify(idempotencyRepository, never()).tryReserve(any(), any());
    }

    @Test
    void replaysCompletedTransactionWhenEquivalentPayloadHasWhitespaceOrCategoryCaseDifferences() throws Exception {
        UUID idemKey = UUID.randomUUID();
        UUID originalTxId = UUID.randomUUID();
        Category food = systemCategory(FOOD_CATEGORY_ID, "Alimentação", "alimentacao", CategoryType.EXPENSE, "utensils");

        ArgumentCaptor<IdempotencyRecord> firstReserveCaptor = ArgumentCaptor.forClass(IdempotencyRecord.class);
        when(idempotencyRepository.tryReserve(firstReserveCaptor.capture(), eq(FIXED_NOW)))
                .thenReturn(true)
                .thenReturn(false);
        when(categoryRepository.findByIdForUser(FOOD_CATEGORY_ID, USER_ID)).thenReturn(Optional.of(food));
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(idempotencyRepository.markCompleted(any(UUID.class), any(IdempotencyRecord.class))).thenReturn(true);

        CreateTransactionCommand original = new CreateTransactionCommand(
                USER_ID,
                idemKey.toString(),
                "EXPENSE",
                "45.90",
                FOOD_CATEGORY_ID.toString().toLowerCase(),
                "2026-04-12",
                "   "
        );
        CreateTransactionResult created = useCase.execute(original);

        String storedBody = objectMapper.writeValueAsString(new TransactionView(
                originalTxId,
                created.transaction().type(),
                created.transaction().amount(),
                created.transaction().currency(),
                created.transaction().category(),
                created.transaction().occurredAt(),
                created.transaction().description(),
                FIXED_NOW,
                FIXED_NOW
        ));
        when(idempotencyRepository.findByUserIdAndKey(USER_ID, idemKey)).thenReturn(Optional.of(
                new IdempotencyRecord(
                        firstReserveCaptor.getValue().id(),
                        USER_ID,
                        idemKey,
                        firstReserveCaptor.getValue().requestHash(),
                        IdempotencyStatus.COMPLETED,
                        201,
                        storedBody,
                        FIXED_NOW.plus(Duration.ofHours(24)),
                        FIXED_NOW,
                        FIXED_NOW
                )
        ));

        CreateTransactionCommand equivalentRetry = new CreateTransactionCommand(
                USER_ID,
                "  " + idemKey + "  ",
                "  EXPENSE  ",
                "  45.90  ",
                "  " + FOOD_CATEGORY_ID.toString().toUpperCase() + "  ",
                "  2026-04-12  ",
                null
        );

        CreateTransactionResult replayed = useCase.execute(equivalentRetry);

        assertThat(replayed.replayed()).isTrue();
        assertThat(replayed.transaction().id()).isEqualTo(originalTxId);
        assertThat(created.transaction().description()).isNull();
    }

    @Test
    void acceptsBoundaryDescriptionOf200CharactersAndBothCategoryForExpenseAndIncome() {
        UUID otherCategoryId = UUID.fromString("10000000-0000-4000-8000-000000000008");
        Category bothCategory = systemCategory(otherCategoryId, "Outros", "outros", CategoryType.BOTH, "tag");
        when(idempotencyRepository.tryReserve(any(), eq(FIXED_NOW))).thenReturn(true);
        when(categoryRepository.findByIdForUser(otherCategoryId, USER_ID)).thenReturn(Optional.of(bothCategory));
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(idempotencyRepository.markCompleted(any(UUID.class), any(IdempotencyRecord.class))).thenReturn(true);

        String exact200 = "x".repeat(200);
        CreateTransactionResult expenseResult = useCase.execute(new CreateTransactionCommand(
                USER_ID,
                UUID.randomUUID().toString(),
                "EXPENSE",
                "0.01",
                otherCategoryId.toString(),
                "2026-04-13",
                "  " + exact200 + "  "
        ));
        CreateTransactionResult incomeResult = useCase.execute(new CreateTransactionCommand(
                USER_ID,
                UUID.randomUUID().toString(),
                "INCOME",
                "1000.00",
                otherCategoryId.toString(),
                "2000-01-01",
                null
        ));

        assertThat(expenseResult.transaction().description()).isEqualTo(exact200);
        assertThat(expenseResult.transaction().amount()).isEqualTo("0.01");
        assertThat(incomeResult.transaction().type()).isEqualTo(TransactionType.INCOME);
        assertThat(incomeResult.transaction().occurredAt()).isEqualTo(LocalDate.of(2000, 1, 1));
    }

    @Test
    void validatesTypeMalformedUuidAndMalformedDateWithSpecMessages() {
        UUID idemKey = UUID.randomUUID();
        ArgumentCaptor<IdempotencyRecord> reservedCaptor = ArgumentCaptor.forClass(IdempotencyRecord.class);
        when(idempotencyRepository.tryReserve(reservedCaptor.capture(), eq(FIXED_NOW))).thenReturn(true);

        CreateTransactionCommand command = new CreateTransactionCommand(
                USER_ID,
                idemKey.toString(),
                "TRANSFER",
                "10.123",
                "not-a-uuid",
                "12/04/2026",
                null
        );

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(TransactionValidationException.class)
                .satisfies(ex -> {
                    TransactionValidationException validationEx = (TransactionValidationException) ex;
                    assertThat(validationEx.errors()).containsExactlyInAnyOrder(
                            new ValidationFailure("type", "Selecione o tipo da transação."),
                            new ValidationFailure("amount", "Informe um valor maior que zero."),
                            new ValidationFailure("categoryId", "Selecione uma categoria."),
                            new ValidationFailure("occurredAt", "Verifique a data informada.")
                    );
                });

        verify(idempotencyRepository).releaseInProgress(reservedCaptor.getValue().id(), USER_ID, idemKey);
    }

    @Test
    void throws409InProgressWhenExistingRecordDisappearsBetweenReserveAndLookup() {
        UUID idemKey = UUID.randomUUID();
        when(idempotencyRepository.tryReserve(any(), eq(FIXED_NOW))).thenReturn(false);
        when(idempotencyRepository.findByUserIdAndKey(USER_ID, idemKey)).thenReturn(Optional.empty());

        CreateTransactionCommand command = new CreateTransactionCommand(
                USER_ID,
                idemKey.toString(),
                "EXPENSE",
                "45.90",
                FOOD_CATEGORY_ID.toString(),
                "2026-04-12",
                null
        );

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(IdempotencyConflictException.class)
                .extracting("code")
                .isEqualTo(IdempotencyConflictException.CODE_IN_PROGRESS);
    }

    private Category systemCategory(UUID id, String name, String slug, CategoryType type, String iconKey) {
        return new Category(id, null, name, slug, type, iconKey, true, FIXED_NOW, FIXED_NOW);
    }
}
