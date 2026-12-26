package com.finora.domain.finance;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface CategoryRepository {

    List<Category> findSystemCategories();

    List<Category> findSystemCategoriesByTransactionType(TransactionType type);

    Optional<Category> findByIdForUser(UUID categoryId, UUID userId);

    List<Category> findByIdsForUser(Set<UUID> categoryIds, UUID userId);
}
