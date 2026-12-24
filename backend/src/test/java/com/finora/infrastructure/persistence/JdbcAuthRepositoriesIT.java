package com.finora.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.finora.FinoraApplication;
import com.finora.domain.auth.Email;
import com.finora.domain.auth.RefreshToken;
import com.finora.domain.auth.RefreshTokenRepository;
import com.finora.domain.auth.User;
import com.finora.domain.auth.UserRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.postgresql.util.PSQLException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@SpringBootTest(classes = FinoraApplication.class)
class JdbcAuthRepositoriesIT {

    private static final String POSTGRES_IMAGE = "postgres:16-alpine";
    private static final String SAMPLE_BCRYPT_HASH =
            "$2a$12$7EqJtq98hPqEX7fNZaFWoOhi5B6c3f6fK6Q5Q6Q5Q6Q5Q6Q5Q6Q5Q";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(POSTGRES_IMAGE);

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("finora.security.jwt.secret", () -> "it-test-jwt-secret-key-at-least-32-bytes-long-01!");
    }

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private JdbcClient jdbcClient;

    @AfterEach
    void cleanUp() {
        jdbcClient.sql("DELETE FROM users").update();
    }

    @Test
    void savesAndFindsUserByIdAndNormalizedEmail() {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        User user = new User(
                UUID.randomUUID(),
                "Lucas Silva",
                new Email("  Lucas.Silva@Finora.APP  "),
                SAMPLE_BCRYPT_HASH,
                now,
                now
        );

        userRepository.save(user);

        assertThat(userRepository.existsByEmail(new Email("lucas.silva@finora.app"))).isTrue();
        assertThat(userRepository.existsByEmail(new Email("other@finora.app"))).isFalse();

        Optional<User> byId = userRepository.findById(user.id());
        assertThat(byId).contains(user);

        Optional<User> byEmail = userRepository.findByEmail(new Email("LUCAS.SILVA@FINORA.APP"));
        assertThat(byEmail).contains(user);
    }

    @Test
    void rejectsDuplicateEmailOnUserSave() {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        Email sharedEmail = new Email("dup@finora.app");
        userRepository.save(new User(UUID.randomUUID(), "First User", sharedEmail, SAMPLE_BCRYPT_HASH, now, now));

        assertConstraintViolation(
                () -> userRepository.save(
                        new User(UUID.randomUUID(), "Second User", sharedEmail, SAMPLE_BCRYPT_HASH, now, now)),
                "uq_users_email"
        );
    }

    @Test
    void returnsEmptyAndZeroForUnknownUsersAndRefreshTokens() {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);

        assertThat(userRepository.findById(UUID.randomUUID())).isEmpty();
        assertThat(userRepository.findByEmail(new Email("missing@finora.app"))).isEmpty();
        assertThat(refreshTokenRepository.findByTokenHash("f".repeat(64))).isEmpty();
        assertThat(refreshTokenRepository.markRevoked(UUID.randomUUID(), now, null)).isFalse();
        assertThat(refreshTokenRepository.revokeFamily(UUID.randomUUID(), now)).isZero();
    }

    @Test
    void enforcesForeignKeyAndCascadeDeleteBetweenUserAndRefreshTokens() {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        RefreshToken orphanToken = new RefreshToken(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                "9".repeat(64),
                now.plusSeconds(604_800),
                null,
                null,
                now,
                now
        );

        assertConstraintViolation(
                () -> refreshTokenRepository.save(orphanToken),
                "fk_refresh_tokens_user"
        );

        User user = userRepository.save(new User(
                UUID.randomUUID(),
                "Carlos Lima",
                new Email("carlos@finora.app"),
                SAMPLE_BCRYPT_HASH,
                now,
                now
        ));
        RefreshToken ownedToken = new RefreshToken(
                UUID.randomUUID(),
                user.id(),
                UUID.randomUUID(),
                "8".repeat(64),
                now.plusSeconds(604_800),
                null,
                null,
                now,
                now
        );
        refreshTokenRepository.save(ownedToken);
        assertThat(refreshTokenRepository.findByTokenHash(ownedToken.tokenHash())).contains(ownedToken);

        jdbcClient.sql("DELETE FROM users WHERE id = :id").param("id", user.id()).update();

        assertThat(refreshTokenRepository.findByTokenHash(ownedToken.tokenHash())).isEmpty();
    }

    private void assertConstraintViolation(ThrowingCallable action, String expectedConstraint) {
        assertThatThrownBy(action)
                .isInstanceOf(DataIntegrityViolationException.class)
                .satisfies(ex -> {
                    PSQLException psqlException = findPsqlException(ex);
                    assertThat((Throwable) psqlException).isNotNull();
                    assertThat(psqlException.getServerErrorMessage()).isNotNull();
                    assertThat(psqlException.getServerErrorMessage().getConstraint())
                            .isEqualTo(expectedConstraint);
                });
    }

    private PSQLException findPsqlException(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof PSQLException psqlException) {
                return psqlException;
            }
            current = current.getCause();
        }
        return null;
    }

    @Test
    void savesRotatesAndRevokesRefreshTokenFamily() {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        User user = userRepository.save(new User(
                UUID.randomUUID(),
                "Maria Souza",
                new Email("maria@finora.app"),
                SAMPLE_BCRYPT_HASH,
                now,
                now
        ));

        UUID familyOne = UUID.randomUUID();
        UUID familyTwo = UUID.randomUUID();
        RefreshToken firstToken = new RefreshToken(
                UUID.randomUUID(),
                user.id(),
                familyOne,
                "1".repeat(64),
                now.plusSeconds(604_800),
                null,
                null,
                now,
                now
        );
        RefreshToken secondToken = new RefreshToken(
                UUID.randomUUID(),
                user.id(),
                familyOne,
                "2".repeat(64),
                now.plusSeconds(604_800),
                null,
                null,
                now,
                now
        );
        RefreshToken otherFamilyToken = new RefreshToken(
                UUID.randomUUID(),
                user.id(),
                familyTwo,
                "3".repeat(64),
                now.plusSeconds(604_800),
                null,
                null,
                now,
                now
        );

        refreshTokenRepository.save(firstToken);
        refreshTokenRepository.save(secondToken);
        refreshTokenRepository.save(otherFamilyToken);

        Instant rotationTime = now.plusSeconds(60);
        boolean firstRevocation = refreshTokenRepository.markRevoked(firstToken.id(), rotationTime, secondToken.id());
        boolean secondRevocation = refreshTokenRepository.markRevoked(
                firstToken.id(), rotationTime.plusSeconds(30), otherFamilyToken.id());

        assertThat(firstRevocation).isTrue();
        assertThat(secondRevocation).isFalse();

        RefreshToken reloadedFirst = refreshTokenRepository.findByTokenHash(firstToken.tokenHash()).orElseThrow();
        assertThat(reloadedFirst.isRevoked()).isTrue();
        assertThat(reloadedFirst.revokedAt()).isEqualTo(rotationTime);
        assertThat(reloadedFirst.replacedByTokenId()).isEqualTo(secondToken.id());

        Instant familyRevocationTime = now.plusSeconds(120);
        int revokedCount = refreshTokenRepository.revokeFamily(familyOne, familyRevocationTime);

        assertThat(revokedCount).isEqualTo(1);

        RefreshToken reloadedSecond = refreshTokenRepository.findByTokenHash(secondToken.tokenHash()).orElseThrow();
        assertThat(reloadedSecond.isRevoked()).isTrue();
        assertThat(reloadedSecond.revokedAt()).isEqualTo(familyRevocationTime);

        RefreshToken reloadedOtherFamily =
                refreshTokenRepository.findByTokenHash(otherFamilyToken.tokenHash()).orElseThrow();
        assertThat(reloadedOtherFamily.isRevoked()).isFalse();
    }
}
