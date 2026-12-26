package com.finora.application.finance;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.finora.domain.finance.Category;
import com.finora.domain.finance.CategoryRepository;
import com.finora.domain.finance.Money;
import com.finora.domain.finance.Transaction;
import com.finora.domain.finance.TransactionDate;
import com.finora.domain.finance.TransactionDraft;
import com.finora.domain.finance.TransactionRepository;
import com.finora.domain.finance.TransactionType;
import com.finora.domain.idempotency.IdempotencyCompletion;
import com.finora.domain.idempotency.IdempotencyKey;
import com.finora.domain.idempotency.IdempotencyRecord;
import com.finora.domain.idempotency.IdempotencyRepository;
import com.finora.domain.idempotency.IdempotencyReservation;
import com.finora.domain.idempotency.IdempotencyStatus;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

@Service
public class CreateTransactionUseCase {

    static final Duration IN_PROGRESS_TTL = Duration.ofSeconds(60);
    static final Duration COMPLETED_TTL = Duration.ofHours(24);
    private static final int CREATED_HTTP_STATUS = 201;
    private static final HexFormat HEX_FORMAT = HexFormat.of();

    private final TransactionRepository transactionRepository;
    private final CategoryRepository categoryRepository;
    private final IdempotencyRepository idempotencyRepository;
    private final TransactionOperations transactionOperations;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    @Autowired
    public CreateTransactionUseCase(
            TransactionRepository transactionRepository,
            CategoryRepository categoryRepository,
            IdempotencyRepository idempotencyRepository,
            TransactionOperations transactionOperations,
            ObjectMapper objectMapper
    ) {
        this(
                transactionRepository,
                categoryRepository,
                idempotencyRepository,
                transactionOperations,
                objectMapper,
                Clock.systemUTC()
        );
    }

    CreateTransactionUseCase(
            TransactionRepository transactionRepository,
            CategoryRepository categoryRepository,
            IdempotencyRepository idempotencyRepository,
            TransactionOperations transactionOperations,
            ObjectMapper objectMapper,
            Clock clock
    ) {
        this.transactionRepository = Objects.requireNonNull(transactionRepository, "transactionRepository must not be null.");
        this.categoryRepository = Objects.requireNonNull(categoryRepository, "categoryRepository must not be null.");
        this.idempotencyRepository = Objects.requireNonNull(idempotencyRepository, "idempotencyRepository must not be null.");
        this.transactionOperations = Objects.requireNonNull(transactionOperations, "transactionOperations must not be null.");
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null.");
        this.clock = Objects.requireNonNull(clock, "clock must not be null.");
    }

    public CreateTransactionResult execute(CreateTransactionCommand command) {
        IdempotencyKey key = parseIdempotencyKey(command.idempotencyKey());
        Instant now = clock.instant();
        String requestHash = hashRequest(command);

        IdempotencyRecord reservationRecord = IdempotencyRecord.start(
                new IdempotencyReservation(UUID.randomUUID(), command.userId(), key, requestHash),
                now,
                IN_PROGRESS_TTL
        );

        if (!idempotencyRepository.tryReserve(reservationRecord, now)) {
            return resolveExistingIdempotency(command.userId(), key, requestHash);
        }

        try {
            return createAndPersist(command, reservationRecord, now);
        } catch (Throwable ex) {
            idempotencyRepository.releaseInProgress(reservationRecord.id(), command.userId(), key.value());
            throw ex;
        }
    }

    private CreateTransactionResult createAndPersist(
            CreateTransactionCommand command,
            IdempotencyRecord reservationRecord,
            Instant now
    ) {
        ValidatedInput input = validateInput(command);
        Category category = categoryRepository.findByIdForUser(input.categoryId(), command.userId())
                .orElseThrow(() -> new TransactionValidationException(
                        List.of(new ValidationFailure("categoryId", "Selecione uma categoria."))
                ));

        TransactionDraft draft = new TransactionDraft(
                UUID.randomUUID(),
                command.userId(),
                category,
                input.type(),
                input.money(),
                input.occurredAt(),
                input.description()
        );
        Transaction transaction = Transaction.create(draft, now);
        TransactionView view = TransactionView.from(transaction, category);
        IdempotencyRecord completedRecord = reservationRecord.complete(
                new IdempotencyCompletion(CREATED_HTTP_STATUS, serializeView(view)),
                clock.instant(),
                COMPLETED_TTL
        );

        transactionOperations.executeWithoutResult(status -> {
            transactionRepository.save(transaction);
            boolean completed = idempotencyRepository.markCompleted(reservationRecord.id(), completedRecord);
            if (!completed) {
                throw IdempotencyConflictException.inProgress();
            }
        });
        return new CreateTransactionResult(view, false);
    }

    private CreateTransactionResult resolveExistingIdempotency(
            UUID userId,
            IdempotencyKey key,
            String requestHash
    ) {
        IdempotencyRecord existing = idempotencyRepository.findByUserIdAndKey(userId, key.value())
                .orElseThrow(IdempotencyConflictException::inProgress);

        if (existing.status() == IdempotencyStatus.IN_PROGRESS) {
            throw IdempotencyConflictException.inProgress();
        }
        if (!existing.matchesRequestHash(requestHash)) {
            throw IdempotencyConflictException.differentPayload();
        }
        return new CreateTransactionResult(deserializeView(existing.responseBody()), true);
    }

    private ValidatedInput validateInput(CreateTransactionCommand command) {
        List<ValidationFailure> errors = new ArrayList<>();
        TransactionType type = parseType(command.type(), errors);
        Money money = parseMoney(command.amount(), errors);
        UUID categoryId = parseCategoryId(command.categoryId(), errors);
        TransactionDate occurredAt = parseOccurredAt(command.occurredAt(), errors);
        String description = validateDescription(command.description(), errors);

        if (!errors.isEmpty()) {
            throw new TransactionValidationException(errors);
        }
        return new ValidatedInput(type, money, categoryId, occurredAt, description);
    }

    private TransactionType parseType(String rawType, List<ValidationFailure> errors) {
        if (rawType == null || rawType.isBlank()) {
            errors.add(new ValidationFailure("type", "Selecione o tipo da transação."));
            return null;
        }
        try {
            return TransactionType.valueOf(rawType.trim());
        } catch (IllegalArgumentException ex) {
            errors.add(new ValidationFailure("type", "Selecione o tipo da transação."));
            return null;
        }
    }

    private Money parseMoney(String rawAmount, List<ValidationFailure> errors) {
        try {
            return Money.of(rawAmount);
        } catch (IllegalArgumentException ex) {
            errors.add(new ValidationFailure("amount", "Informe um valor maior que zero."));
            return null;
        }
    }

    private UUID parseCategoryId(String rawCategoryId, List<ValidationFailure> errors) {
        if (rawCategoryId == null || rawCategoryId.isBlank()) {
            errors.add(new ValidationFailure("categoryId", "Selecione uma categoria."));
            return null;
        }
        try {
            return UUID.fromString(rawCategoryId.trim());
        } catch (IllegalArgumentException ex) {
            errors.add(new ValidationFailure("categoryId", "Selecione uma categoria."));
            return null;
        }
    }

    private TransactionDate parseOccurredAt(String rawOccurredAt, List<ValidationFailure> errors) {
        if (rawOccurredAt == null || rawOccurredAt.isBlank()) {
            errors.add(new ValidationFailure("occurredAt", "Verifique a data informada."));
            return null;
        }
        try {
            LocalDate parsed = LocalDate.parse(rawOccurredAt.trim());
            return TransactionDate.of(parsed, clock);
        } catch (DateTimeParseException | IllegalArgumentException ex) {
            errors.add(new ValidationFailure("occurredAt", "Verifique a data informada."));
            return null;
        }
    }

    private String validateDescription(String rawDescription, List<ValidationFailure> errors) {
        if (rawDescription == null || rawDescription.isBlank()) {
            return null;
        }
        String trimmed = rawDescription.trim();
        if (trimmed.length() > Transaction.MAX_DESCRIPTION_LENGTH) {
            errors.add(new ValidationFailure("description", "A descrição deve ter no máximo 200 caracteres."));
            return null;
        }
        return trimmed;
    }

    private IdempotencyKey parseIdempotencyKey(String rawKey) {
        try {
            return IdempotencyKey.parse(rawKey);
        } catch (IllegalArgumentException ex) {
            throw new InvalidIdempotencyKeyException(ex.getMessage(), ex);
        }
    }

    private String hashRequest(CreateTransactionCommand command) {
        CanonicalRequest canonical = new CanonicalRequest(
                normalizeTrim(command.type()),
                normalizeTrim(command.amount()),
                normalizeLowerTrim(command.categoryId()),
                normalizeTrim(command.occurredAt()),
                normalizeOptionalDescription(command.description())
        );
        try {
            String json = objectMapper.writeValueAsString(canonical);
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(json.getBytes(StandardCharsets.UTF_8));
            return HEX_FORMAT.formatHex(hashed);
        } catch (JsonProcessingException | NoSuchAlgorithmException ex) {
            throw new IllegalStateException("Failed to compute idempotency request hash.", ex);
        }
    }

    private String serializeView(TransactionView view) {
        try {
            return objectMapper.writeValueAsString(view);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize transaction response for idempotency.", ex);
        }
    }

    private TransactionView deserializeView(String json) {
        try {
            return objectMapper.readValue(json, TransactionView.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to deserialize stored idempotency response.", ex);
        }
    }

    private static String normalizeTrim(String value) {
        return value == null ? null : value.trim();
    }

    private static String normalizeLowerTrim(String value) {
        return value == null ? null : value.trim().toLowerCase(Locale.ROOT);
    }

    private static String normalizeOptionalDescription(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private record CanonicalRequest(
            String type,
            String amount,
            String categoryId,
            String occurredAt,
            String description
    ) {
    }

    private record ValidatedInput(
            TransactionType type,
            Money money,
            UUID categoryId,
            TransactionDate occurredAt,
            String description
    ) {
    }
}
