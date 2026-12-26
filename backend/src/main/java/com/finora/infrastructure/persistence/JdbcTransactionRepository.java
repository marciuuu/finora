package com.finora.infrastructure.persistence;

import com.finora.domain.finance.CurrencyCode;
import com.finora.domain.finance.Money;
import com.finora.domain.finance.Transaction;
import com.finora.domain.finance.TransactionDate;
import com.finora.domain.finance.TransactionRepository;
import com.finora.domain.finance.TransactionType;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcTransactionRepository implements TransactionRepository {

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
        return jdbcClient.sql("""
                        SELECT id, user_id, category_id, type, amount, currency,
                               occurred_at, description, created_at, updated_at, deleted_at
                        FROM transactions
                        WHERE id = :id
                          AND user_id = :userId
                          AND deleted_at IS NULL
                        """)
                .param("id", id)
                .param("userId", userId)
                .query(this::mapTransaction)
                .optional();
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
}
