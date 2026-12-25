package com.finora.application.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.finora.domain.auth.Email;
import com.finora.domain.auth.User;
import com.finora.domain.auth.UserRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class GetCurrentUserUseCaseTest {

    @Mock
    private UserRepository userRepository;

    private GetCurrentUserUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = new GetCurrentUserUseCase(userRepository);
    }

    @Test
    void returnsUserWhenFoundById() {
        UUID userId = UUID.randomUUID();
        Instant now = Instant.parse("2026-04-15T12:00:00Z");
        User user = new User(userId, "Lucas Silva", new Email("lucas@finora.app"), "$2a$12$hash", now, now);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));

        User result = useCase.execute(userId);

        assertThat(result).isEqualTo(user);
    }

    @Test
    void throwsAuthenticatedUserNotFoundWhenUserIdIsNull() {
        assertThatThrownBy(() -> useCase.execute(null))
                .isInstanceOf(AuthenticatedUserNotFoundException.class);

        verifyNoInteractions(userRepository);
    }

    @Test
    void throwsAuthenticatedUserNotFoundWhenUserDoesNotExist() {
        UUID missingId = UUID.randomUUID();
        when(userRepository.findById(missingId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(missingId))
                .isInstanceOf(AuthenticatedUserNotFoundException.class);
    }
}
