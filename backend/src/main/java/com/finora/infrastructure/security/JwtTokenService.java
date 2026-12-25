package com.finora.infrastructure.security;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.finora.application.auth.AccessTokenIssuer;
import com.finora.domain.auth.User;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class JwtTokenService implements AccessTokenIssuer {

    private static final String ALLOWED_ALGORITHM = "HS256";
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final long ALLOWED_CLOCK_SKEW_SECONDS = 30L;

    private final JwtProperties properties;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final byte[] signingKeyBytes;

    @Autowired
    public JwtTokenService(JwtProperties properties, ObjectMapper objectMapper) {
        this(properties, objectMapper, Clock.systemUTC());
    }

    JwtTokenService(JwtProperties properties, ObjectMapper objectMapper, Clock clock) {
        if (properties == null || objectMapper == null || clock == null) {
            throw new IllegalArgumentException("JwtTokenService dependencies must not be null.");
        }
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.signingKeyBytes = properties.secret().getBytes(StandardCharsets.UTF_8);
    }

    public String generateAccessToken(User user) {
        if (user == null) {
            throw new IllegalArgumentException("User must not be null.");
        }
        Instant issuedAt = clock.instant();
        Instant expiresAt = issuedAt.plusSeconds(properties.accessTokenTtlSeconds());

        String encodedHeader = encodeJson(Map.of("alg", ALLOWED_ALGORITHM, "typ", "JWT"));
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("sub", user.id().toString());
        claims.put("email", user.email().value());
        claims.put("iss", properties.issuer());
        claims.put("aud", properties.audience());
        claims.put("iat", issuedAt.getEpochSecond());
        claims.put("exp", expiresAt.getEpochSecond());
        claims.put("jti", UUID.randomUUID().toString());

        String encodedPayload = encodeJson(claims);
        String signingInput = encodedHeader + "." + encodedPayload;
        String encodedSignature = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(computeHmac(signingInput));
        return signingInput + "." + encodedSignature;
    }

    public AuthenticatedUser verifyAccessToken(String token) {
        String[] parts = splitToken(token);
        validateHeader(parts[0]);
        verifySignature(parts[0] + "." + parts[1], parts[2]);
        JsonNode payload = parseJsonNode(parts[1]);
        validateClaims(payload);
        return extractPrincipal(payload);
    }

    public long accessTokenTtlSeconds() {
        return properties.accessTokenTtlSeconds();
    }

    private String[] splitToken(String token) {
        if (token == null || token.isBlank()) {
            throw new InvalidJwtException("Access token is missing.");
        }
        String[] parts = token.split("\\.", -1);
        if (parts.length != 3 || parts[0].isBlank() || parts[1].isBlank() || parts[2].isBlank()) {
            throw new InvalidJwtException("Access token format is invalid.");
        }
        return parts;
    }

    private void validateHeader(String encodedHeader) {
        JsonNode header = parseJsonNode(encodedHeader);
        String algorithm = textClaim(header, "alg");
        if (!ALLOWED_ALGORITHM.equals(algorithm)) {
            throw new InvalidJwtException("Access token algorithm is not allowed.");
        }
    }

    private void verifySignature(String signingInput, String encodedSignature) {
        byte[] providedSignature = decodeBase64Url(encodedSignature);
        byte[] expectedSignature = computeHmac(signingInput);
        if (!MessageDigest.isEqual(expectedSignature, providedSignature)) {
            throw new InvalidJwtException("Access token signature is invalid.");
        }
    }

    private void validateClaims(JsonNode payload) {
        if (!properties.issuer().equals(textClaim(payload, "iss"))) {
            throw new InvalidJwtException("Access token issuer is invalid.");
        }
        if (!properties.audience().equals(textClaim(payload, "aud"))) {
            throw new InvalidJwtException("Access token audience is invalid.");
        }
        long nowSeconds = clock.instant().getEpochSecond();
        long exp = longClaim(payload, "exp");
        if (nowSeconds >= exp) {
            throw new InvalidJwtException("Access token is expired.");
        }
        long iat = longClaim(payload, "iat");
        if (iat > nowSeconds + ALLOWED_CLOCK_SKEW_SECONDS) {
            throw new InvalidJwtException("Access token issued-at claim is in the future.");
        }
    }

    private AuthenticatedUser extractPrincipal(JsonNode payload) {
        String subject = textClaim(payload, "sub");
        String email = textClaim(payload, "email");
        if (subject == null || email == null || email.isBlank()) {
            throw new InvalidJwtException("Access token principal claims are missing.");
        }
        try {
            return new AuthenticatedUser(UUID.fromString(subject), email);
        } catch (IllegalArgumentException ex) {
            throw new InvalidJwtException("Access token subject is not a valid UUID.", ex);
        }
    }

    private String encodeJson(Map<String, Object> data) {
        try {
            byte[] jsonBytes = objectMapper.writeValueAsBytes(data);
            return Base64.getUrlEncoder().withoutPadding().encodeToString(jsonBytes);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize JWT segment.", ex);
        }
    }

    private JsonNode parseJsonNode(String encodedSegment) {
        try {
            return objectMapper.readTree(decodeBase64Url(encodedSegment));
        } catch (IOException ex) {
            throw new InvalidJwtException("Access token JSON segment is malformed.", ex);
        }
    }

    private byte[] decodeBase64Url(String encoded) {
        try {
            return Base64.getUrlDecoder().decode(encoded);
        } catch (IllegalArgumentException ex) {
            throw new InvalidJwtException("Access token base64url encoding is invalid.", ex);
        }
    }

    private byte[] computeHmac(String signingInput) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(signingKeyBytes, HMAC_ALGORITHM));
            return mac.doFinal(signingInput.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("HMAC-SHA256 signing failed.", ex);
        }
    }

    private String textClaim(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return (value != null && value.isTextual()) ? value.asText() : null;
    }

    private long longClaim(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || !value.isIntegralNumber()) {
            throw new InvalidJwtException("Access token numeric claim is missing or invalid.");
        }
        return value.asLong();
    }
}
