package com.finora.infrastructure.security;

import com.finora.domain.auth.PasswordHasher;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class BcryptPasswordHasher implements PasswordHasher {

    public static final int MIN_STRENGTH = 12;

    private final BCryptPasswordEncoder encoder;

    public BcryptPasswordHasher() {
        this(MIN_STRENGTH);
    }

    public BcryptPasswordHasher(int strength) {
        if (strength < MIN_STRENGTH) {
            throw new IllegalArgumentException("BCrypt strength must be at least " + MIN_STRENGTH + ".");
        }
        this.encoder = new BCryptPasswordEncoder(strength);
    }

    @Override
    public String hash(String rawPassword) {
        if (rawPassword == null || rawPassword.isBlank()) {
            throw new IllegalArgumentException("Raw password must not be blank.");
        }
        return encoder.encode(rawPassword);
    }

    @Override
    public boolean matches(String rawPassword, String passwordHash) {
        if (rawPassword == null || rawPassword.isBlank()
                || passwordHash == null || passwordHash.isBlank()) {
            return false;
        }
        return encoder.matches(rawPassword, passwordHash);
    }
}
