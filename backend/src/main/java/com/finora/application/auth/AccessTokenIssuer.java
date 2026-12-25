package com.finora.application.auth;

import com.finora.domain.auth.User;

public interface AccessTokenIssuer {

    String generateAccessToken(User user);

    long accessTokenTtlSeconds();
}
