package com.finora.application.finance;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.finora.domain.finance.TransactionRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DeleteTransactionUseCaseTest {

    private static final UUID USER_A = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID USER_B = UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");
    private static final UUID TX_ID = UUID.fromString("cccccccc-cccc-4ccc-8ccc-cccccccccccc");
    private static final Instant NOW = Instant.parse("2026-04-12T15:30:00Z");

    private TransactionRepository transactionRepository;
    private DeleteTransactionUseCase useCase;

    @BeforeEach
    void setUp() {
        transactionRepository = mock(TransactionRepository.class);
        useCase = new DeleteTransactionUseCase(transactionRepository, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void softDeletesActiveTransactionOwnedByAuthenticatedUser() {
        when(transactionRepository.softDelete(TX_ID, USER_A, NOW)).thenReturn(true);

        useCase.execute(USER_A, TX_ID);

        verify(transactionRepository).softDelete(TX_ID, USER_A, NOW);
    }

    @Test
    void throwsNotFoundWhenTransactionDoesNotExistIsAlreadyDeletedOrBelongsToAnotherUser() {
        when(transactionRepository.softDelete(TX_ID, USER_B, NOW)).thenReturn(false);

        assertThatThrownBy(() -> useCase.execute(USER_B, TX_ID))
                .isInstanceOf(TransactionNotFoundException.class);
    }
}
