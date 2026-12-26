package com.finora.application.finance;

import com.finora.domain.finance.TransactionRepository;
import java.time.Clock;
import java.util.Objects;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DeleteTransactionUseCase {

    private final TransactionRepository transactionRepository;
    private final Clock clock;

    @Autowired
    public DeleteTransactionUseCase(TransactionRepository transactionRepository) {
        this(transactionRepository, Clock.systemUTC());
    }

    DeleteTransactionUseCase(TransactionRepository transactionRepository, Clock clock) {
        this.transactionRepository = Objects.requireNonNull(transactionRepository, "transactionRepository must not be null.");
        this.clock = Objects.requireNonNull(clock, "clock must not be null.");
    }

    @Transactional
    public void execute(UUID userId, UUID transactionId) {
        boolean deleted = transactionRepository.softDelete(transactionId, userId, clock.instant());
        if (!deleted) {
            throw new TransactionNotFoundException();
        }
    }
}
