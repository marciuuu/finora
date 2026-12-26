package com.finora.infrastructure.persistence;

import com.finora.domain.finance.Category;
import com.finora.domain.finance.CategoryRepository;
import com.finora.domain.finance.CategoryType;
import com.finora.domain.finance.TransactionType;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcCategoryRepository implements CategoryRepository {

    private static final String SELECT_CATEGORY_COLUMNS = """
            SELECT id, user_id, name, slug, type, icon_key, is_system, created_at, updated_at
            FROM categories
            """;

    private static final String ORDER_BY_RELEVANCE_AND_NAME = """
            ORDER BY CASE WHEN slug = 'outros' THEN 1 ELSE 0 END, name ASC, id ASC
            """;

    private final JdbcClient jdbcClient;

    public JdbcCategoryRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public List<Category> findSystemCategories() {
        return jdbcClient.sql(SELECT_CATEGORY_COLUMNS + "WHERE is_system = TRUE " + ORDER_BY_RELEVANCE_AND_NAME)
                .query(this::mapCategory)
                .list();
    }

    @Override
    public List<Category> findSystemCategoriesByTransactionType(TransactionType type) {
        return jdbcClient.sql(
                        SELECT_CATEGORY_COLUMNS
                                + "WHERE is_system = TRUE AND type IN (:type, 'BOTH') "
                                + ORDER_BY_RELEVANCE_AND_NAME
                )
                .param("type", type.name())
                .query(this::mapCategory)
                .list();
    }

    @Override
    public Optional<Category> findByIdForUser(UUID categoryId, UUID userId) {
        if (categoryId == null || userId == null) {
            return Optional.empty();
        }
        return jdbcClient.sql(
                        SELECT_CATEGORY_COLUMNS
                                + "WHERE id = :id AND (is_system = TRUE OR user_id = :userId)"
                )
                .param("id", categoryId)
                .param("userId", userId)
                .query(this::mapCategory)
                .optional();
    }

    @Override
    public List<Category> findByIdsForUser(Set<UUID> categoryIds, UUID userId) {
        if (categoryIds == null || categoryIds.isEmpty() || userId == null) {
            return List.of();
        }
        return jdbcClient.sql(
                        SELECT_CATEGORY_COLUMNS
                                + "WHERE id IN (:ids) AND (is_system = TRUE OR user_id = :userId)"
                )
                .param("ids", List.copyOf(categoryIds))
                .param("userId", userId)
                .query(this::mapCategory)
                .list();
    }

    private Category mapCategory(ResultSet rs, int rowNum) throws SQLException {
        return new Category(
                rs.getObject("id", UUID.class),
                rs.getObject("user_id", UUID.class),
                rs.getString("name"),
                rs.getString("slug"),
                CategoryType.valueOf(rs.getString("type")),
                rs.getString("icon_key"),
                rs.getBoolean("is_system"),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                rs.getObject("updated_at", OffsetDateTime.class).toInstant()
        );
    }
}
