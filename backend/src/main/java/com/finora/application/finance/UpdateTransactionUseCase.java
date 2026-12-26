package com.finora.application.finance;

import com.finora.domain.finance.Category;
import com.finora.domain.finance.CategoryRepository;
import com.finora.domain.finance.Money;
import com.finora.domain.finance.Transaction;
import com.finora.domain.finance.TransactionDate;
import com.finora.domain.finance.TransactionDraft;
import com.finora.domain.finance.TransactionRepository;
import com.finora.domain.finance.TransactionType;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UpdateTransactionUseCase {

    private final TransactionRepository transactionRepository;
    private final CategoryRepository categoryRepository;
    private final Clock clock;

    @Autowired
    public UpdateTransactionUseCase(
            TransactionRepository transactionRepository,
            CategoryRepository categoryRepository
    ) {
        this(transactionRepository, categoryRepository, Clock.systemUTC());
    }

    UpdateTransactionUseCase(
            TransactionRepository transactionRepository,
            CategoryRepository categoryRepository,
            Clock clock
    ) {
        this.transactionRepository = Objects.requireNonNull(transactionRepository, "transactionRepository must not be null.");
        this.categoryRepository = Objects.requireNonNull(categoryRepository, "categoryRepository must not be null.");
        this.clock = Objects.requireNonNull(clock, "clock must not be null.");
    }

    @Transactional
    public TransactionView execute(UpdateTransactionCommand command) {
        Transaction existing = transactionRepository.findActiveByIdAndUserIdForUpdate(command.transactionId(), command.userId())
                .orElseThrow(TransactionNotFoundException::new);

        ValidatedPatch patch = validateAndMerge(existing, command);
        Category category = categoryRepository.findByIdForUser(patch.categoryId(), command.userId())
                .orElseThrow(() -> new TransactionValidationException(
                        List.of(new ValidationFailure("categoryId", "Selecione uma categoria."))
                ));

        TransactionDraft updatedDraft = new TransactionDraft(
                existing.id(),
                command.userId(),
                category,
                patch.type(),
                patch.money(),
                patch.occurredAt(),
                patch.description()
        );
        Transaction updated = existing.update(updatedDraft, clock.instant());

        boolean persisted = transactionRepository.updateActive(updated, existing.updatedAt());
        if (!persisted) {
            throw new TransactionNotFoundException();
        }
        return TransactionView.from(updated, category);
    }

    private ValidatedPatch validateAndMerge(Transaction existing, UpdateTransactionCommand command) {
        List<ValidationFailure> errors = new ArrayList<>();

        TransactionType type = command.type().present()
                ? TransactionFieldValidator.parseType(command.type().value(), errors)
                : existing.type();
        Money money = command.amount().present()
                ? TransactionFieldValidator.parseMoney(command.amount().value(), errors)
                : existing.money();
        UUID categoryId = command.categoryId().present()
                ? TransactionFieldValidator.parseCategoryId(command.categoryId().value(), errors)
                : existing.categoryId();
        TransactionDate occurredAt = command.occurredAt().present()
                ? TransactionFieldValidator.parseOccurredAt(command.occurredAt().value(), clock, errors)
                : existing.occurredAt();
        String description = command.description().present()
                ? TransactionFieldValidator.validateDescription(command.description().value(), errors)
                : existing.description();

        if (!errors.isEmpty()) {
            throw new TransactionValidationException(errors);
        }
        return new ValidatedPatch(type, money, categoryId, occurredAt, description);
    }

    private record ValidatedPatch(
            TransactionType type,
            Money money,
            UUID categoryId,
            TransactionDate occurredAt,
            String description
    ) {
    }
}
