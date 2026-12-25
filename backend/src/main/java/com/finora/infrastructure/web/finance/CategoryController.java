package com.finora.infrastructure.web.finance;

import com.finora.application.finance.ListCategoriesUseCase;
import com.finora.domain.finance.Category;
import com.finora.domain.finance.TransactionType;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/categories")
public class CategoryController {

    private final ListCategoriesUseCase listCategoriesUseCase;

    public CategoryController(ListCategoriesUseCase listCategoriesUseCase) {
        this.listCategoriesUseCase = listCategoriesUseCase;
    }

    @GetMapping
    public ResponseEntity<CategoryListResponse> listCategories(
            @RequestParam(name = "type", required = false) TransactionType type
    ) {
        List<Category> categories = type == null
                ? listCategoriesUseCase.listAll()
                : listCategoriesUseCase.listByType(type);
        List<CategoryResponse> items = categories.stream()
                .map(CategoryResponse::from)
                .toList();
        return ResponseEntity.ok(new CategoryListResponse(items));
    }
}
