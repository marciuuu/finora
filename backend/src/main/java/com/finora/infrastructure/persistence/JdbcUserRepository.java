package com.finora.infrastructure.persistence;

import com.finora.domain.auth.Email;
import com.finora.domain.auth.User;
import com.finora.domain.auth.UserRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcUserRepository implements UserRepository {

    private static final String SELECT_USER_COLUMNS = """
            SELECT id, name, email, password_hash, created_at, updated_at
            FROM users
            """;

    private final JdbcClient jdbcClient;

    public JdbcUserRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public User save(User user) {
        jdbcClient.sql("""
                        INSERT INTO users (id, name, email, password_hash, created_at, updated_at)
                        VALUES (:id, :name, :email, :passwordHash, :createdAt, :updatedAt)
                        """)
                .param("id", user.id())
                .param("name", user.name())
                .param("email", user.email().value())
                .param("passwordHash", user.passwordHash())
                .param("createdAt", toUtcOffsetDateTime(user.createdAt()))
                .param("updatedAt", toUtcOffsetDateTime(user.updatedAt()))
                .update();
        return user;
    }

    @Override
    public Optional<User> findById(UUID id) {
        return jdbcClient.sql(SELECT_USER_COLUMNS + "WHERE id = :id")
                .param("id", id)
                .query(this::mapUser)
                .optional();
    }

    @Override
    public Optional<User> findByEmail(Email email) {
        return jdbcClient.sql(SELECT_USER_COLUMNS + "WHERE email = :email")
                .param("email", email.value())
                .query(this::mapUser)
                .optional();
    }

    @Override
    public boolean existsByEmail(Email email) {
        return Boolean.TRUE.equals(
                jdbcClient.sql("SELECT EXISTS(SELECT 1 FROM users WHERE email = :email)")
                        .param("email", email.value())
                        .query(Boolean.class)
                        .single()
        );
    }

    private User mapUser(ResultSet rs, int rowNum) throws SQLException {
        return new User(
                rs.getObject("id", UUID.class),
                rs.getString("name"),
                new Email(rs.getString("email")),
                rs.getString("password_hash"),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                rs.getObject("updated_at", OffsetDateTime.class).toInstant()
        );
    }

    private OffsetDateTime toUtcOffsetDateTime(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}
