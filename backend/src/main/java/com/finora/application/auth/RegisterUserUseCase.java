package com.finora.application.auth;

import com.finora.domain.DomainValidationException;
import com.finora.domain.auth.Email;
import com.finora.domain.auth.PasswordHasher;
import com.finora.domain.auth.User;
import com.finora.domain.auth.UserRepository;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RegisterUserUseCase {

    private static final int MIN_PASSWORD_LENGTH = 8;
    private static final int MAX_PASSWORD_UTF8_BYTES = 72;
    private static final Pattern PASSWORD_POLICY = Pattern.compile("^(?=.*[A-Za-z])(?=.*\\d).+$");

    private final UserRepository userRepository;
    private final PasswordHasher passwordHasher;
    private final SessionIssuer sessionIssuer;
    private final Clock clock;

    @Autowired
    public RegisterUserUseCase(
            UserRepository userRepository,
            PasswordHasher passwordHasher,
            SessionIssuer sessionIssuer
    ) {
        this(userRepository, passwordHasher, sessionIssuer, Clock.systemUTC());
    }

    RegisterUserUseCase(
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
    public AuthSessionResult execute(RegisterUserCommand command) {
        validatePassword(command.rawPassword());
        Email normalizedEmail = new Email(command.email());
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new EmailAlreadyRegisteredException();
        }

        Instant now = clock.instant();
        String passwordHash = passwordHasher.hash(command.rawPassword());
        User newUser = new User(UUID.randomUUID(), command.name(), normalizedEmail, passwordHash, now, now);
        User savedUser = persistUser(newUser);
        return sessionIssuer.issueNewFamily(savedUser, now);
    }

    private User persistUser(User newUser) {
        try {
            return userRepository.save(newUser);
        } catch (DataIntegrityViolationException ex) {
            throw new EmailAlreadyRegisteredException();
        }
    }

    private void validatePassword(String rawPassword) {
        if (rawPassword == null || rawPassword.isBlank()) {
            throw new DomainValidationException("Password must not be blank.");
        }
        if (rawPassword.length() < MIN_PASSWORD_LENGTH) {
            throw new DomainValidationException("Password length must be at least 8 characters.");
        }
        if (rawPassword.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_UTF8_BYTES) {
            throw new DomainValidationException("Password must not exceed 72 UTF-8 bytes.");
        }
        if (!PASSWORD_POLICY.matcher(rawPassword).matches()) {
            throw new DomainValidationException("Password must contain at least one letter and one digit.");
        }
    }
}
