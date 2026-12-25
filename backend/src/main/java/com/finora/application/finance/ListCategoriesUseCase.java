package com.finora.application.finance;

import com.finora.domain.finance.Category;
import com.finora.domain.finance.CategoryRepository;
import com.finora.domain.finance.TransactionType;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class ListCategoriesUseCase {

    private final CategoryRepository categoryRepository;

    public ListCategoriesUseCase(CategoryRepository categoryRepository) {
        this.categoryRepository = categoryRepository;
    }

    public List<Category> listAll() {
        return categoryRepository.findSystemCategories();
    }

    public List<Category> listByType(TransactionType type) {
        if (type == null) {
            throw new IllegalArgumentException("Transaction type must not be null.");
        }
        return categoryRepository.findSystemCategoriesByTransactionType(type);
    }
}
