package com.finora.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.finora.domain.auth.Email;
import com.finora.domain.auth.User;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;

class JwtTokenServiceTest {

    private static final String TEST_SECRET = "finora-test-jwt-secret-key-at-least-32-bytes-long!";
    private static final String OTHER_SECRET = "another-secret-key-with-at-least-32-bytes-length!!";
    private static final String ISSUER = "finora-api";
    private static final String AUDIENCE = "finora-web";
    private static final Instant FIXED_NOW = Instant.parse("2026-04-12T15:00:00Z");

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Clock fixedClock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);

    @Test
    void generatesAndVerifiesValidAccessToken() {
        JwtTokenService service = new JwtTokenService(defaultProperties(), objectMapper, fixedClock);
        User user = sampleUser();

        String token = service.generateAccessToken(user);
        AuthenticatedUser principal = service.verifyAccessToken(token);

        assertThat(principal.userId()).isEqualTo(user.id());
        assertThat(principal.email()).isEqualTo("lucas@finora.app");
        assertThat(service.accessTokenTtlSeconds()).isEqualTo(900L);
    }

    @Test
    void rejectsExpiredToken() {
        JwtTokenService issuerService = new JwtTokenService(defaultProperties(), objectMapper, fixedClock);
        String token = issuerService.generateAccessToken(sampleUser());

        Clock expiredClock = Clock.fixed(FIXED_NOW.plusSeconds(900), ZoneOffset.UTC);
        JwtTokenService verifierService = new JwtTokenService(defaultProperties(), objectMapper, expiredClock);

        assertThatThrownBy(() -> verifierService.verifyAccessToken(token))
                .isInstanceOf(InvalidJwtException.class);
    }

    @Test
    void rejectsTokenWithInvalidSignature() {
        JwtTokenService otherSigner = new JwtTokenService(
                new JwtProperties(OTHER_SECRET, ISSUER, AUDIENCE, 900L), objectMapper, fixedClock);
        JwtTokenService verifier = new JwtTokenService(defaultProperties(), objectMapper, fixedClock);

        String forgedToken = otherSigner.generateAccessToken(sampleUser());

        assertThatThrownBy(() -> verifier.verifyAccessToken(forgedToken))
                .isInstanceOf(InvalidJwtException.class);
    }

    @Test
    void rejectsAlgNoneToken() {
        JwtTokenService verifier = new JwtTokenService(defaultProperties(), objectMapper, fixedClock);
        String header = base64Url("{\"alg\":\"none\",\"typ\":\"JWT\"}");
        String payload = base64Url(
                "{\"sub\":\"" + UUID.randomUUID()
                        + "\",\"email\":\"lucas@finora.app\",\"iss\":\"" + ISSUER
                        + "\",\"aud\":\"" + AUDIENCE
                        + "\",\"iat\":" + FIXED_NOW.getEpochSecond()
                        + ",\"exp\":" + FIXED_NOW.plusSeconds(300).getEpochSecond() + "}"
        );
        String algNoneToken = header + "." + payload + ".";

        assertThatThrownBy(() -> verifier.verifyAccessToken(algNoneToken))
                .isInstanceOf(InvalidJwtException.class);
    }

    @Test
    void rejectsNonAllowlistedAlgorithm() {
        JwtTokenService verifier = new JwtTokenService(defaultProperties(), objectMapper, fixedClock);
        String header = base64Url("{\"alg\":\"HS512\",\"typ\":\"JWT\"}");
        String payload = base64Url("{\"sub\":\"" + UUID.randomUUID() + "\"}");
        String token = header + "." + payload + "." + base64Url("fake-sig");

        assertThatThrownBy(() -> verifier.verifyAccessToken(token))
                .isInstanceOf(InvalidJwtException.class);
    }

    @Test
    void rejectsWrongIssuer() {
        JwtTokenService wrongIssuerSigner = new JwtTokenService(
                new JwtProperties(TEST_SECRET, "other-issuer", AUDIENCE, 900L), objectMapper, fixedClock);
        JwtTokenService verifier = new JwtTokenService(defaultProperties(), objectMapper, fixedClock);

        String token = wrongIssuerSigner.generateAccessToken(sampleUser());

        assertThatThrownBy(() -> verifier.verifyAccessToken(token))
                .isInstanceOf(InvalidJwtException.class);
    }

    @Test
    void rejectsWrongAudience() {
        JwtTokenService wrongAudienceSigner = new JwtTokenService(
                new JwtProperties(TEST_SECRET, ISSUER, "other-audience", 900L), objectMapper, fixedClock);
        JwtTokenService verifier = new JwtTokenService(defaultProperties(), objectMapper, fixedClock);

        String token = wrongAudienceSigner.generateAccessToken(sampleUser());

        assertThatThrownBy(() -> verifier.verifyAccessToken(token))
                .isInstanceOf(InvalidJwtException.class);
    }

    @Test
    void rejectsMalformedOrBlankTokensWithoutLeakingTokenInMessage() {
        JwtTokenService verifier = new JwtTokenService(defaultProperties(), objectMapper, fixedClock);
        String sensitiveFakeToken = "secret-part-1.secret-part-2.secret-part-3";

        assertThatThrownBy(() -> verifier.verifyAccessToken(null))
                .isInstanceOf(InvalidJwtException.class);
        assertThatThrownBy(() -> verifier.verifyAccessToken("not-a-jwt"))
                .isInstanceOf(InvalidJwtException.class);
        assertThatThrownBy(() -> verifier.verifyAccessToken(sensitiveFakeToken))
                .isInstanceOf(InvalidJwtException.class)
                .satisfies(ex -> assertThat(ex.getMessage()).doesNotContain("secret-part"));
    }

    @Test
    void acceptsTokenOneSecondBeforeExpiration() {
        JwtTokenService issuerService = new JwtTokenService(defaultProperties(), objectMapper, fixedClock);
        User user = sampleUser();
        String token = issuerService.generateAccessToken(user);

        Clock justBeforeExpiry = Clock.fixed(FIXED_NOW.plusSeconds(899), ZoneOffset.UTC);
        JwtTokenService verifierService = new JwtTokenService(defaultProperties(), objectMapper, justBeforeExpiry);

        AuthenticatedUser principal = verifierService.verifyAccessToken(token);
        assertThat(principal.userId()).isEqualTo(user.id());
    }

    @Test
    void rejectsLowercaseHs256Algorithm() {
        JwtTokenService verifier = new JwtTokenService(defaultProperties(), objectMapper, fixedClock);
        String token = signToken(
                "{\"alg\":\"hs256\",\"typ\":\"JWT\"}",
                "{\"sub\":\"" + UUID.randomUUID()
                        + "\",\"email\":\"lucas@finora.app\",\"iss\":\"" + ISSUER
                        + "\",\"aud\":\"" + AUDIENCE
                        + "\",\"iat\":" + FIXED_NOW.getEpochSecond()
                        + ",\"exp\":" + FIXED_NOW.plusSeconds(300).getEpochSecond() + "}"
        );

        assertThatThrownBy(() -> verifier.verifyAccessToken(token))
                .isInstanceOf(InvalidJwtException.class);
    }

    @Test
    void validatesIssuedAtClockSkewBoundary() {
        JwtTokenService verifier = new JwtTokenService(defaultProperties(), objectMapper, fixedClock);
        UUID userId = UUID.randomUUID();

        String withinSkewToken = signToken(
                "{\"alg\":\"HS256\",\"typ\":\"JWT\"}",
                "{\"sub\":\"" + userId
                        + "\",\"email\":\"lucas@finora.app\",\"iss\":\"" + ISSUER
                        + "\",\"aud\":\"" + AUDIENCE
                        + "\",\"iat\":" + FIXED_NOW.plusSeconds(30).getEpochSecond()
                        + ",\"exp\":" + FIXED_NOW.plusSeconds(300).getEpochSecond() + "}"
        );
        assertThat(verifier.verifyAccessToken(withinSkewToken).userId()).isEqualTo(userId);

        String beyondSkewToken = signToken(
                "{\"alg\":\"HS256\",\"typ\":\"JWT\"}",
                "{\"sub\":\"" + userId
                        + "\",\"email\":\"lucas@finora.app\",\"iss\":\"" + ISSUER
                        + "\",\"aud\":\"" + AUDIENCE
                        + "\",\"iat\":" + FIXED_NOW.plusSeconds(31).getEpochSecond()
                        + ",\"exp\":" + FIXED_NOW.plusSeconds(300).getEpochSecond() + "}"
        );
        assertThatThrownBy(() -> verifier.verifyAccessToken(beyondSkewToken))
                .isInstanceOf(InvalidJwtException.class);
    }

    @Test
    void rejectsMissingOrNonNumericExpAndIatClaims() {
        JwtTokenService verifier = new JwtTokenService(defaultProperties(), objectMapper, fixedClock);
        String sub = UUID.randomUUID().toString();

        String missingExp = signToken(
                "{\"alg\":\"HS256\",\"typ\":\"JWT\"}",
                "{\"sub\":\"" + sub + "\",\"email\":\"lucas@finora.app\",\"iss\":\"" + ISSUER
                        + "\",\"aud\":\"" + AUDIENCE + "\",\"iat\":" + FIXED_NOW.getEpochSecond() + "}"
        );
        String nonNumericExp = signToken(
                "{\"alg\":\"HS256\",\"typ\":\"JWT\"}",
                "{\"sub\":\"" + sub + "\",\"email\":\"lucas@finora.app\",\"iss\":\"" + ISSUER
                        + "\",\"aud\":\"" + AUDIENCE + "\",\"iat\":" + FIXED_NOW.getEpochSecond()
                        + ",\"exp\":\"9999999999\"}"
        );
        String missingIat = signToken(
                "{\"alg\":\"HS256\",\"typ\":\"JWT\"}",
                "{\"sub\":\"" + sub + "\",\"email\":\"lucas@finora.app\",\"iss\":\"" + ISSUER
                        + "\",\"aud\":\"" + AUDIENCE + "\",\"exp\":" + FIXED_NOW.plusSeconds(300).getEpochSecond() + "}"
        );

        assertThatThrownBy(() -> verifier.verifyAccessToken(missingExp))
                .isInstanceOf(InvalidJwtException.class);
        assertThatThrownBy(() -> verifier.verifyAccessToken(nonNumericExp))
                .isInstanceOf(InvalidJwtException.class);
        assertThatThrownBy(() -> verifier.verifyAccessToken(missingIat))
                .isInstanceOf(InvalidJwtException.class);
    }

    @Test
    void rejectsInvalidSubjectOrMissingPrincipalClaims() {
        JwtTokenService verifier = new JwtTokenService(defaultProperties(), objectMapper, fixedClock);

        String nonUuidSub = signToken(
                "{\"alg\":\"HS256\",\"typ\":\"JWT\"}",
                "{\"sub\":\"not-a-uuid\",\"email\":\"lucas@finora.app\",\"iss\":\"" + ISSUER
                        + "\",\"aud\":\"" + AUDIENCE + "\",\"iat\":" + FIXED_NOW.getEpochSecond()
                        + ",\"exp\":" + FIXED_NOW.plusSeconds(300).getEpochSecond() + "}"
        );
        String missingEmail = signToken(
                "{\"alg\":\"HS256\",\"typ\":\"JWT\"}",
                "{\"sub\":\"" + UUID.randomUUID() + "\",\"iss\":\"" + ISSUER
                        + "\",\"aud\":\"" + AUDIENCE + "\",\"iat\":" + FIXED_NOW.getEpochSecond()
                        + ",\"exp\":" + FIXED_NOW.plusSeconds(300).getEpochSecond() + "}"
        );

        assertThatThrownBy(() -> verifier.verifyAccessToken(nonUuidSub))
                .isInstanceOf(InvalidJwtException.class);
        assertThatThrownBy(() -> verifier.verifyAccessToken(missingEmail))
                .isInstanceOf(InvalidJwtException.class);
    }

    @Test
    void jwtPropertiesRejectsWeakSecretAndExcessiveTtl() {
        assertThatThrownBy(() -> new JwtProperties("a".repeat(31), ISSUER, AUDIENCE, 900L))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(new JwtProperties("a".repeat(32), ISSUER, AUDIENCE, 900L).accessTokenTtlSeconds())
                .isEqualTo(900L);
        assertThatThrownBy(() -> new JwtProperties(TEST_SECRET, "   ", AUDIENCE, 900L))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new JwtProperties(TEST_SECRET, ISSUER, "   ", 900L))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new JwtProperties(TEST_SECRET, ISSUER, AUDIENCE, 901L))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new JwtProperties(TEST_SECRET, ISSUER, AUDIENCE, 0L))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void jwtPropertiesToStringRedactsSecret() {
        String rendered = defaultProperties().toString();

        assertThat(rendered).contains("[REDACTED]");
        assertThat(rendered).doesNotContain(TEST_SECRET);
    }

    @Test
    void corsPropertiesRejectsWildcardEmptyOrBlankOrigin() {
        assertThatThrownBy(() -> new CorsProperties(null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CorsProperties(List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CorsProperties(List.of("   ")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CorsProperties(List.of("*")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private JwtProperties defaultProperties() {
        return new JwtProperties(TEST_SECRET, ISSUER, AUDIENCE, 900L);
    }

    private User sampleUser() {
        return new User(
                UUID.randomUUID(),
                "Lucas Silva",
                new Email("lucas@finora.app"),
                "$2a$12$abcdefghijklmnopqrstuuABCDEFGHIJKLMNOPQRSTUVWXYZ01234",
                FIXED_NOW,
                FIXED_NOW
        );
    }

    private String base64Url(String raw) {
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    private String signToken(String headerJson, String payloadJson) {
        String signingInput = base64Url(headerJson) + "." + base64Url(payloadJson);
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(TEST_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String signature = Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(mac.doFinal(signingInput.getBytes(StandardCharsets.UTF_8)));
            return signingInput + "." + signature;
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
