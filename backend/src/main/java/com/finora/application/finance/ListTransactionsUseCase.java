package com.finora.application.finance;

import com.finora.domain.finance.Category;
import com.finora.domain.finance.CategoryRepository;
import com.finora.domain.finance.Transaction;
import com.finora.domain.finance.TransactionPage;
import com.finora.domain.finance.TransactionRepository;
import com.finora.domain.finance.TransactionSearchCriteria;
import com.finora.domain.finance.TransactionType;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

@Service
public class ListTransactionsUseCase {

    private final TransactionRepository transactionRepository;
    private final CategoryRepository categoryRepository;

    public ListTransactionsUseCase(
            TransactionRepository transactionRepository,
            CategoryRepository categoryRepository
    ) {
        this.transactionRepository = Objects.requireNonNull(transactionRepository, "transactionRepository must not be null.");
        this.categoryRepository = Objects.requireNonNull(categoryRepository, "categoryRepository must not be null.");
    }

    public TransactionPageView execute(ListTransactionsQuery query) {
        TransactionSearchCriteria criteria = parseAndValidateCriteria(query);
        TransactionPage page = transactionRepository.findActivePage(criteria);
        if (page.items().isEmpty()) {
            return new TransactionPageView(List.of(), page.page(), page.size(), page.totalElements(), page.totalPages());
        }

        Map<UUID, Category> categoriesById = loadCategories(page.items(), criteria.userId());
        List<TransactionView> views = page.items().stream()
                .map(tx -> toView(tx, categoriesById))
                .toList();
        return new TransactionPageView(views, page.page(), page.size(), page.totalElements(), page.totalPages());
    }

    private TransactionSearchCriteria parseAndValidateCriteria(ListTransactionsQuery query) {
        List<ValidationFailure> errors = new ArrayList<>();
        LocalDate from = parseOptionalDate(query.from(), "from", errors);
        LocalDate to = parseOptionalDate(query.to(), "to", errors);
        if (from != null && to != null && from.isAfter(to)) {
            errors.add(new ValidationFailure("from", "A data inicial não pode ser posterior à data final."));
        }

        UUID categoryId = parseOptionalUuid(query.categoryId(), errors);
        TransactionType type = parseOptionalType(query.type(), errors);
        int page = resolvePage(query.page(), errors);
        int size = resolveSize(query.size(), errors);

        if (!errors.isEmpty()) {
            throw new TransactionValidationException(errors);
        }
        return new TransactionSearchCriteria(query.userId(), from, to, categoryId, type, page, size);
    }

    private Map<UUID, Category> loadCategories(List<Transaction> transactions, UUID userId) {
        Set<UUID> categoryIds = transactions.stream()
                .map(Transaction::categoryId)
                .collect(Collectors.toSet());
        return categoryRepository.findByIdsForUser(categoryIds, userId).stream()
                .collect(Collectors.toMap(Category::id, Function.identity()));
    }

    private TransactionView toView(Transaction transaction, Map<UUID, Category> categoriesById) {
        Category category = categoriesById.get(transaction.categoryId());
        if (category == null) {
            throw new IllegalStateException("Category not found for transaction " + transaction.id());
        }
        return TransactionView.from(transaction, category);
    }

    private static LocalDate parseOptionalDate(String raw, String field, List<ValidationFailure> errors) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(raw.trim());
        } catch (DateTimeParseException ex) {
            errors.add(new ValidationFailure(field, "Verifique a data informada."));
            return null;
        }
    }

    private static UUID parseOptionalUuid(String raw, List<ValidationFailure> errors) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException ex) {
            errors.add(new ValidationFailure("categoryId", "Selecione uma categoria."));
            return null;
        }
    }

    private static TransactionType parseOptionalType(String raw, List<ValidationFailure> errors) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return TransactionType.valueOf(raw.trim());
        } catch (IllegalArgumentException ex) {
            errors.add(new ValidationFailure("type", "Selecione o tipo da transação."));
            return null;
        }
    }

    private static int resolvePage(Integer rawPage, List<ValidationFailure> errors) {
        int page = rawPage != null ? rawPage : TransactionSearchCriteria.DEFAULT_PAGE;
        if (page < 0) {
            errors.add(new ValidationFailure("page", "O número da página deve ser maior ou igual a zero."));
            return TransactionSearchCriteria.DEFAULT_PAGE;
        }
        return page;
    }

    private static int resolveSize(Integer rawSize, List<ValidationFailure> errors) {
        int size = rawSize != null ? rawSize : TransactionSearchCriteria.DEFAULT_PAGE_SIZE;
        if (size < 1 || size > TransactionSearchCriteria.MAX_PAGE_SIZE) {
            errors.add(new ValidationFailure("size", "O tamanho da página deve estar entre 1 e 50."));
            return TransactionSearchCriteria.DEFAULT_PAGE_SIZE;
        }
        return size;
    }
}
