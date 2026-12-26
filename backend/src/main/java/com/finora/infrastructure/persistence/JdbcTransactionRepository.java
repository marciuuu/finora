package com.finora.infrastructure.persistence;

import com.finora.domain.finance.CategoryExpenseTotal;
import com.finora.domain.finance.CurrencyCode;
import com.finora.domain.finance.Money;
import com.finora.domain.finance.MonthlyTotals;
import com.finora.domain.finance.Transaction;
import com.finora.domain.finance.TransactionDate;
import com.finora.domain.finance.TransactionPage;
import com.finora.domain.finance.TransactionRepository;
import com.finora.domain.finance.TransactionSearchCriteria;
import com.finora.domain.finance.TransactionType;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcTransactionRepository implements TransactionRepository {

    private static final String SELECT_COLUMNS = """
            SELECT id, user_id, category_id, type, amount, currency,
                   occurred_at, description, created_at, updated_at, deleted_at
            FROM transactions
            """;

    private final JdbcClient jdbcClient;

    public JdbcTransactionRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Transaction save(Transaction transaction) {
        jdbcClient.sql("""
                        INSERT INTO transactions (
                            id, user_id, category_id, type, amount, currency,
                            occurred_at, description, created_at, updated_at, deleted_at
                        ) VALUES (
                            :id, :userId, :categoryId, :type, :amount, :currency,
                            :occurredAt, :description, :createdAt, :updatedAt, :deletedAt
                        )
                        """)
                .param("id", transaction.id())
                .param("userId", transaction.userId())
                .param("categoryId", transaction.categoryId())
                .param("type", transaction.type().name())
                .param("amount", transaction.money().amount())
                .param("currency", transaction.money().currency().name())
                .param("occurredAt", transaction.occurredAt().value())
                .param("description", transaction.description())
                .param("createdAt", toOffsetDateTime(transaction.createdAt()))
                .param("updatedAt", toOffsetDateTime(transaction.updatedAt()))
                .param("deletedAt", transaction.deletedAt() != null ? toOffsetDateTime(transaction.deletedAt()) : null)
                .update();
        return transaction;
    }

    @Override
    public Optional<Transaction> findActiveByIdAndUserId(UUID id, UUID userId) {
        return jdbcClient.sql(SELECT_COLUMNS + """
                        WHERE id = :id
                          AND user_id = :userId
                          AND deleted_at IS NULL
                        """)
                .param("id", id)
                .param("userId", userId)
                .query(this::mapTransaction)
                .optional();
    }

    @Override
    public Optional<Transaction> findActiveByIdAndUserIdForUpdate(UUID id, UUID userId) {
        return jdbcClient.sql(SELECT_COLUMNS + """
                        WHERE id = :id
                          AND user_id = :userId
                          AND deleted_at IS NULL
                        FOR UPDATE
                        """)
                .param("id", id)
                .param("userId", userId)
                .query(this::mapTransaction)
                .optional();
    }

    @Override
    public TransactionPage findActivePage(TransactionSearchCriteria criteria) {
        WhereClause whereClause = buildFilterClause(criteria);

        long totalElements = jdbcClient.sql("SELECT COUNT(*) FROM transactions " + whereClause.sql())
                .params(whereClause.params())
                .query(Long.class)
                .single();

        if (totalElements == 0) {
            return TransactionPage.of(List.of(), criteria.page(), criteria.size(), 0);
        }

        Map<String, Object> pageParams = new LinkedHashMap<>(whereClause.params());
        pageParams.put("limit", criteria.size());
        pageParams.put("offset", criteria.offset());

        List<Transaction> items = jdbcClient.sql(
                        SELECT_COLUMNS
                                + whereClause.sql()
                                + " ORDER BY occurred_at DESC, created_at DESC, id DESC LIMIT :limit OFFSET :offset"
                )
                .params(pageParams)
                .query(this::mapTransaction)
                .list();

        return TransactionPage.of(items, criteria.page(), criteria.size(), totalElements);
    }

    @Override
    public boolean updateActive(Transaction transaction, Instant expectedUpdatedAt) {
        int updatedRows = jdbcClient.sql("""
                        UPDATE transactions
                        SET category_id = :categoryId,
                            type = :type,
                            amount = :amount,
                            currency = :currency,
                            occurred_at = :occurredAt,
                            description = :description,
                            updated_at = :updatedAt
                        WHERE id = :id
                          AND user_id = :userId
                          AND deleted_at IS NULL
                          AND updated_at = :expectedUpdatedAt
                        """)
                .param("categoryId", transaction.categoryId())
                .param("type", transaction.type().name())
                .param("amount", transaction.money().amount())
                .param("currency", transaction.money().currency().name())
                .param("occurredAt", transaction.occurredAt().value())
                .param("description", transaction.description())
                .param("updatedAt", toOffsetDateTime(transaction.updatedAt()))
                .param("id", transaction.id())
                .param("userId", transaction.userId())
                .param("expectedUpdatedAt", toOffsetDateTime(expectedUpdatedAt))
                .update();
        return updatedRows == 1;
    }

    @Override
    public boolean softDelete(UUID id, UUID userId, Instant deletedAt) {
        OffsetDateTime deletedAtUtc = toOffsetDateTime(deletedAt);
        int updatedRows = jdbcClient.sql("""
                        UPDATE transactions
                        SET deleted_at = :deletedAt,
                            updated_at = :updatedAt
                        WHERE id = :id
                          AND user_id = :userId
                          AND deleted_at IS NULL
                        """)
                .param("deletedAt", deletedAtUtc)
                .param("updatedAt", deletedAtUtc)
                .param("id", id)
                .param("userId", userId)
                .update();
        return updatedRows == 1;
    }

    @Override
    public MonthlyTotals summarizeMonthlyTotals(UUID userId, LocalDate fromInclusive, LocalDate toInclusive) {
        return jdbcClient.sql("""
                        SELECT
                            COALESCE(SUM(CASE WHEN type = 'INCOME' THEN amount ELSE 0 END), 0) AS total_income,
                            COALESCE(SUM(CASE WHEN type = 'EXPENSE' THEN amount ELSE 0 END), 0) AS total_expense
                        FROM transactions
                        WHERE user_id = :userId
                          AND deleted_at IS NULL
                          AND occurred_at >= :fromDate
                          AND occurred_at <= :toDate
                        """)
                .param("userId", userId)
                .param("fromDate", fromInclusive)
                .param("toDate", toInclusive)
                .query((rs, rowNum) -> new MonthlyTotals(
                        rs.getBigDecimal("total_income"),
                        rs.getBigDecimal("total_expense")
                ))
                .single();
    }

    @Override
    public List<CategoryExpenseTotal> summarizeMonthlyExpensesByCategory(
            UUID userId,
            LocalDate fromInclusive,
            LocalDate toInclusive
    ) {
        return jdbcClient.sql("""
                        SELECT
                            c.id AS category_id,
                            c.name AS category_name,
                            c.icon_key AS icon_key,
                            SUM(t.amount) AS total
                        FROM transactions t
                        JOIN categories c ON c.id = t.category_id
                        WHERE t.user_id = :userId
                          AND t.deleted_at IS NULL
                          AND t.type = 'EXPENSE'
                          AND t.occurred_at >= :fromDate
                          AND t.occurred_at <= :toDate
                        GROUP BY c.id, c.name, c.icon_key
                        ORDER BY total DESC, c.name ASC
                        """)
                .param("userId", userId)
                .param("fromDate", fromInclusive)
                .param("toDate", toInclusive)
                .query((rs, rowNum) -> new CategoryExpenseTotal(
                        rs.getObject("category_id", UUID.class),
                        rs.getString("category_name"),
                        rs.getString("icon_key"),
                        rs.getBigDecimal("total")
                ))
                .list();
    }

    private WhereClause buildFilterClause(TransactionSearchCriteria criteria) {
        StringBuilder sql = new StringBuilder("WHERE user_id = :userId AND deleted_at IS NULL");
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("userId", criteria.userId());

        if (criteria.from() != null) {
            sql.append(" AND occurred_at >= :fromDate");
            params.put("fromDate", criteria.from());
        }
        if (criteria.to() != null) {
            sql.append(" AND occurred_at <= :toDate");
            params.put("toDate", criteria.to());
        }
        if (criteria.categoryId() != null) {
            sql.append(" AND category_id = :categoryId");
            params.put("categoryId", criteria.categoryId());
        }
        if (criteria.type() != null) {
            sql.append(" AND type = :type");
            params.put("type", criteria.type().name());
        }
        return new WhereClause(sql.toString(), params);
    }

    private Transaction mapTransaction(ResultSet rs, int rowNum) throws SQLException {
        OffsetDateTime deletedAt = rs.getObject("deleted_at", OffsetDateTime.class);
        return new Transaction(
                rs.getObject("id", UUID.class),
                rs.getObject("user_id", UUID.class),
                rs.getObject("category_id", UUID.class),
                TransactionType.valueOf(rs.getString("type")),
                Money.fromPersistence(
                        rs.getBigDecimal("amount"),
                        CurrencyCode.valueOf(rs.getString("currency").trim())
                ),
                TransactionDate.fromPersistence(rs.getObject("occurred_at", LocalDate.class)),
                rs.getString("description"),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                rs.getObject("updated_at", OffsetDateTime.class).toInstant(),
                deletedAt != null ? deletedAt.toInstant() : null
        );
    }

    private static OffsetDateTime toOffsetDateTime(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private record WhereClause(String sql, Map<String, Object> params) {
    }
}
