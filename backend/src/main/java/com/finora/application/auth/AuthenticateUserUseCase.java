package com.finora.application.auth;

import com.finora.domain.auth.Email;
import com.finora.domain.auth.PasswordHasher;
import com.finora.domain.auth.User;
import com.finora.domain.auth.UserRepository;
import java.time.Clock;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthenticateUserUseCase {

    // Pre-computed BCrypt (cost 12) hash used to equalize timing when email is not found.
    private static final String DUMMY_PASSWORD_HASH =
            "$2a$12$7EqJtq98hPqEX7fNZaFWoOhi5B6c3f6fK6Q5Q6Q5Q6Q5Q6Q5Q6Q5Q";

    private final UserRepository userRepository;
    private final PasswordHasher passwordHasher;
    private final SessionIssuer sessionIssuer;
    private final Clock clock;

    @Autowired
    public AuthenticateUserUseCase(
            UserRepository userRepository,
            PasswordHasher passwordHasher,
            SessionIssuer sessionIssuer
    ) {
        this(userRepository, passwordHasher, sessionIssuer, Clock.systemUTC());
    }

    AuthenticateUserUseCase(
            UserRepository userRepository,
            PasswordHasher passwordHasher,
            SessionIssuer sessionIssuer,
            Clock clock
    ) {
        this.userRepository = userRepository;
        this.passwordHasher = passwordHasher;
        this.sessionIssuer = sessionIssuer;
        this.clock = clock;
    }

    @Transactional
    public AuthSessionResult execute(AuthenticateUserCommand command) {
        if (command == null || command.rawPassword() == null || command.rawPassword().isBlank()) {
            throw new InvalidCredentialsException();
        }
        Email normalizedEmail = parseEmailOrFail(command.email());
        Optional<User> maybeUser = userRepository.findByEmail(normalizedEmail);
        if (maybeUser.isEmpty()) {
            passwordHasher.matches(command.rawPassword(), DUMMY_PASSWORD_HASH);
            throw new InvalidCredentialsException();
        }

        User user = maybeUser.get();
        if (!passwordHasher.matches(command.rawPassword(), user.passwordHash())) {
            throw new InvalidCredentialsException();
        }
        return sessionIssuer.issueNewFamily(user, clock.instant());
    }

    private Email parseEmailOrFail(String rawEmail) {
        try {
            return new Email(rawEmail);
        } catch (IllegalArgumentException ex) {
            throw new InvalidCredentialsException();
        }
    }
}
