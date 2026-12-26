package com.finora.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.finora.domain.finance.Category;
import com.finora.domain.finance.CategoryType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

class JdbcCategoryRepositoryTest {

    private static final Instant NOW = Instant.parse("2026-04-12T12:00:00Z");

    @Test
    @SuppressWarnings("unchecked")
    void findByIdForUserFiltersBySystemOrOwnerAndReturnsEmptyWhenOtherUserRequestsPrivateCategory() {
        JdbcClient jdbcClient = mock(JdbcClient.class);
        JdbcClient.StatementSpec statementSpec = mock(JdbcClient.StatementSpec.class);
        JdbcClient.MappedQuerySpec<Category> mappedQuerySpec = mock(JdbcClient.MappedQuerySpec.class);

        UUID categoryId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID otherUserId = UUID.randomUUID();
        Category privateCategory = new Category(
                categoryId, ownerId, "Privada", "privada", CategoryType.EXPENSE, "tag", false, NOW, NOW
        );

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        when(jdbcClient.sql(sqlCaptor.capture())).thenReturn(statementSpec);
        when(statementSpec.param(anyString(), any())).thenReturn(statementSpec);
        when(statementSpec.query(any(RowMapper.class))).thenReturn(mappedQuerySpec);
        when(mappedQuerySpec.optional())
                .thenReturn(Optional.of(privateCategory))
                .thenReturn(Optional.empty());

        JdbcCategoryRepository repository = new JdbcCategoryRepository(jdbcClient);

        Optional<Category> ownerResult = repository.findByIdForUser(categoryId, ownerId);
        Optional<Category> otherUserResult = repository.findByIdForUser(categoryId, otherUserId);

        assertThat(ownerResult).contains(privateCategory);
        assertThat(otherUserResult).isEmpty();
        assertThat(sqlCaptor.getAllValues())
                .allSatisfy(sql -> assertThat(sql)
                        .contains("WHERE id = :id AND (is_system = TRUE OR user_id = :userId)"));
        verify(statementSpec).param("userId", ownerId);
        verify(statementSpec).param("userId", otherUserId);
    }

    @Test
    void findByIdForUserReturnsEmptyWithoutQueryWhenIdOrUserIdIsNull() {
        JdbcClient jdbcClient = mock(JdbcClient.class);
        JdbcCategoryRepository repository = new JdbcCategoryRepository(jdbcClient);

        assertThat(repository.findByIdForUser(null, UUID.randomUUID())).isEmpty();
        assertThat(repository.findByIdForUser(UUID.randomUUID(), null)).isEmpty();
        verifyNoInteractions(jdbcClient);
    }

    @Test
    @SuppressWarnings("unchecked")
    void findByIdsForUserFiltersBySystemOrOwnerWithParameterizedIds() {
        JdbcClient jdbcClient = mock(JdbcClient.class);
        JdbcClient.StatementSpec statementSpec = mock(JdbcClient.StatementSpec.class);
        JdbcClient.MappedQuerySpec<Category> mappedQuerySpec = mock(JdbcClient.MappedQuerySpec.class);

        UUID categoryId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        Category systemCategory = new Category(
                categoryId, null, "Alimentação", "alimentacao", CategoryType.EXPENSE, "utensils", true, NOW, NOW
        );

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        when(jdbcClient.sql(sqlCaptor.capture())).thenReturn(statementSpec);
        when(statementSpec.param(anyString(), any())).thenReturn(statementSpec);
        when(statementSpec.query(any(RowMapper.class))).thenReturn(mappedQuerySpec);
        when(mappedQuerySpec.list()).thenReturn(List.of(systemCategory));

        JdbcCategoryRepository repository = new JdbcCategoryRepository(jdbcClient);

        List<Category> results = repository.findByIdsForUser(Set.of(categoryId), ownerId);

        assertThat(results).containsExactly(systemCategory);
        assertThat(sqlCaptor.getValue())
                .contains("WHERE id IN (:ids) AND (is_system = TRUE OR user_id = :userId)");
        verify(statementSpec).param("ids", List.of(categoryId));
        verify(statementSpec).param("userId", ownerId);
    }

    @Test
    void findByIdsForUserReturnsEmptyWithoutQueryWhenIdsEmptyOrNullOrUserIdNull() {
        JdbcClient jdbcClient = mock(JdbcClient.class);
        JdbcCategoryRepository repository = new JdbcCategoryRepository(jdbcClient);

        assertThat(repository.findByIdsForUser(null, UUID.randomUUID())).isEmpty();
        assertThat(repository.findByIdsForUser(Set.of(), UUID.randomUUID())).isEmpty();
        assertThat(repository.findByIdsForUser(Set.of(UUID.randomUUID()), null)).isEmpty();
        verifyNoInteractions(jdbcClient);
    }
}
