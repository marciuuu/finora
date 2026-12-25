package com.finora.application.auth;

import com.finora.domain.auth.User;
import com.finora.domain.auth.UserRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class GetCurrentUserUseCase {

    private final UserRepository userRepository;

    public GetCurrentUserUseCase(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public User execute(UUID userId) {
        if (userId == null) {
            throw new AuthenticatedUserNotFoundException();
        }
        return userRepository.findById(userId)
                .orElseThrow(AuthenticatedUserNotFoundException::new);
    }
}
