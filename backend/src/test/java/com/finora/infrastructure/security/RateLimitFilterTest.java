package com.finora.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.finora.infrastructure.web.ProblemDetailFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.json.ProblemDetailJacksonMixin;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class RateLimitFilterTest {

    private ObjectMapper objectMapper;
    private RateLimitFilter filter;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        objectMapper.addMixIn(ProblemDetail.class, ProblemDetailJacksonMixin.class);
        RateLimitProperties properties = new RateLimitProperties(true, 2, 3);
        filter = new RateLimitFilter(properties, new ProblemDetailFactory(), objectMapper);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void blocksAuthRequestsExceedingPerMinuteLimitWith429AndRetryAfter() throws Exception {
        for (int i = 0; i < 2; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/auth/login");
            req.setRemoteAddr("203.0.113.10");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }

        MockHttpServletRequest blockedReq = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        blockedReq.setRemoteAddr("203.0.113.10");
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        filter.doFilter(blockedReq, blockedRes, new MockFilterChain());

        assertThat(blockedRes.getStatus()).isEqualTo(429);
        assertThat(blockedRes.getHeader("Retry-After")).isNotBlank();
        assertThat(Long.parseLong(blockedRes.getHeader("Retry-After"))).isGreaterThanOrEqualTo(1L);
        assertThat(blockedRes.getContentType()).startsWith(MediaType.APPLICATION_PROBLEM_JSON_VALUE);

        JsonNode problem = objectMapper.readTree(blockedRes.getContentAsString());
        assertThat(problem.get("code").asText()).isEqualTo("RATE_LIMIT_EXCEEDED");
        assertThat(problem.get("status").asInt()).isEqualTo(429);
    }

    @Test
    void isolatesRateLimitBucketsByClientIp() throws Exception {
        for (int i = 0; i < 2; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/auth/register");
            req.setRemoteAddr("198.51.100.1");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }

        MockHttpServletRequest otherIpReq = new MockHttpServletRequest("POST", "/api/v1/auth/register");
        otherIpReq.setRemoteAddr("198.51.100.2");
        MockHttpServletResponse otherIpRes = new MockHttpServletResponse();
        filter.doFilter(otherIpReq, otherIpRes, new MockFilterChain());

        assertThat(otherIpRes.getStatus()).isEqualTo(200);
    }

    @Test
    void skipsNonAuthEndpoints() throws Exception {
        for (int i = 0; i < 5; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("GET", "/actuator/health");
            req.setRemoteAddr("192.0.2.5");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }
    }

    @Test
    void isolatesRateLimitBucketsByAuthRouteForSameIp() throws Exception {
        for (int i = 0; i < 2; i++) {
            MockHttpServletRequest loginReq = new MockHttpServletRequest("POST", "/api/v1/auth/login");
            loginReq.setRemoteAddr("203.0.113.20");
            MockHttpServletResponse loginRes = new MockHttpServletResponse();
            filter.doFilter(loginReq, loginRes, new MockFilterChain());
            assertThat(loginRes.getStatus()).isEqualTo(200);
        }

        MockHttpServletRequest blockedLogin = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        blockedLogin.setRemoteAddr("203.0.113.20");
        MockHttpServletResponse blockedLoginRes = new MockHttpServletResponse();
        filter.doFilter(blockedLogin, blockedLoginRes, new MockFilterChain());
        assertThat(blockedLoginRes.getStatus()).isEqualTo(429);

        MockHttpServletRequest refreshReq = new MockHttpServletRequest("POST", "/api/v1/auth/refresh");
        refreshReq.setRemoteAddr("203.0.113.20");
        MockHttpServletResponse refreshRes = new MockHttpServletResponse();
        filter.doFilter(refreshReq, refreshRes, new MockFilterChain());
        assertThat(refreshRes.getStatus()).isEqualTo(200);
    }

    @Test
    void evictsOnlyLeastRecentlyUsedBucketWithoutClearingActiveBuckets() throws Exception {
        RateLimitFilter boundedFilter = new RateLimitFilter(
                new RateLimitProperties(true, 2, 3),
                new ProblemDetailFactory(),
                objectMapper,
                3
        );

        // Exhaust IP A
        for (int i = 0; i < 2; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/auth/login");
            req.setRemoteAddr("203.0.113.1");
            MockHttpServletResponse res = new MockHttpServletResponse();
            boundedFilter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }

        // Fill capacity with IP B and IP C
        for (String ip : new String[]{"203.0.113.2", "203.0.113.3"}) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/auth/login");
            req.setRemoteAddr(ip);
            MockHttpServletResponse res = new MockHttpServletResponse();
            boundedFilter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }

        // Access IP A again (blocked, and now most recently used; IP B is eldest)
        MockHttpServletRequest retryA = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        retryA.setRemoteAddr("203.0.113.1");
        MockHttpServletResponse retryARes = new MockHttpServletResponse();
        boundedFilter.doFilter(retryA, retryARes, new MockFilterChain());
        assertThat(retryARes.getStatus()).isEqualTo(429);

        // Insert IP D -> evicts only IP B, NOT IP A
        MockHttpServletRequest reqD = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        reqD.setRemoteAddr("203.0.113.4");
        MockHttpServletResponse resD = new MockHttpServletResponse();
        boundedFilter.doFilter(reqD, resD, new MockFilterChain());
        assertThat(resD.getStatus()).isEqualTo(200);

        // IP A must still be blocked (no global clear)
        MockHttpServletRequest stillBlockedA = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        stillBlockedA.setRemoteAddr("203.0.113.1");
        MockHttpServletResponse stillBlockedARes = new MockHttpServletResponse();
        boundedFilter.doFilter(stillBlockedA, stillBlockedARes, new MockFilterChain());
        assertThat(stillBlockedARes.getStatus()).isEqualTo(429);
    }

    @Test
    void usesRemoteAddrAndIgnoresSpoofedXForwardedForHeader() throws Exception {
        for (int i = 0; i < 2; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/auth/login");
            req.setRemoteAddr("203.0.113.50");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }

        MockHttpServletRequest spoofedReq = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        spoofedReq.setRemoteAddr("203.0.113.50");
        spoofedReq.addHeader("X-Forwarded-For", "198.51.100.99");
        MockHttpServletResponse spoofedRes = new MockHttpServletResponse();
        filter.doFilter(spoofedReq, spoofedRes, new MockFilterChain());

        assertThat(spoofedRes.getStatus()).isEqualTo(429);
    }

    @Test
    void bypassesRateLimitingWhenDisabled() throws Exception {
        RateLimitFilter disabledFilter = new RateLimitFilter(
                new RateLimitProperties(false, 1, 1),
                new ProblemDetailFactory(),
                objectMapper
        );

        for (int i = 0; i < 4; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/auth/login");
            req.setRemoteAddr("203.0.113.60");
            MockHttpServletResponse res = new MockHttpServletResponse();
            disabledFilter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }
    }

    @Test
    void bypassesOptionsPreflightRequestsOnAuthEndpoints() throws Exception {
        for (int i = 0; i < 4; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("OPTIONS", "/api/v1/auth/login");
            req.setRemoteAddr("203.0.113.61");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }
    }

    @Test
    void resetBucketsRestoresQuotaForPreviouslyBlockedIp() throws Exception {
        for (int i = 0; i < 2; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/auth/login");
            req.setRemoteAddr("203.0.113.62");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }

        MockHttpServletRequest blockedReq = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        blockedReq.setRemoteAddr("203.0.113.62");
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        filter.doFilter(blockedReq, blockedRes, new MockFilterChain());
        assertThat(blockedRes.getStatus()).isEqualTo(429);

        filter.resetBuckets();

        MockHttpServletRequest afterResetReq = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        afterResetReq.setRemoteAddr("203.0.113.62");
        MockHttpServletResponse afterResetRes = new MockHttpServletResponse();
        filter.doFilter(afterResetReq, afterResetRes, new MockFilterChain());
        assertThat(afterResetRes.getStatus()).isEqualTo(200);
    }

    @Test
    void rateLimitsTransactionMutationsPerAuthenticatedUserAndSkipsReads() throws Exception {
        UUID userA = UUID.randomUUID();
        UUID userB = UUID.randomUUID();

        authenticate(userA, "usera@finora.app");
        for (int i = 0; i < 3; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/transactions");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }

        MockHttpServletRequest blockedReq = new MockHttpServletRequest("POST", "/api/v1/transactions");
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        filter.doFilter(blockedReq, blockedRes, new MockFilterChain());
        assertThat(blockedRes.getStatus()).isEqualTo(429);
        assertThat(blockedRes.getHeader("Retry-After")).isNotBlank();

        // GET on /api/v1/transactions is not a mutation and must not be blocked
        MockHttpServletRequest getReq = new MockHttpServletRequest("GET", "/api/v1/transactions");
        MockHttpServletResponse getRes = new MockHttpServletResponse();
        filter.doFilter(getReq, getRes, new MockFilterChain());
        assertThat(getRes.getStatus()).isEqualTo(200);

        // User B has an isolated bucket
        authenticate(userB, "userb@finora.app");
        MockHttpServletRequest userBReq = new MockHttpServletRequest("POST", "/api/v1/transactions");
        MockHttpServletResponse userBRes = new MockHttpServletResponse();
        filter.doFilter(userBReq, userBRes, new MockFilterChain());
        assertThat(userBRes.getStatus()).isEqualTo(200);
    }

    @Test
    void passesUnauthenticatedTransactionMutationThroughToSecurityAuthorization() throws Exception {
        SecurityContextHolder.clearContext();
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/transactions");
        MockHttpServletResponse res = new MockHttpServletResponse();
        filter.doFilter(req, res, new MockFilterChain());
        assertThat(res.getStatus()).isEqualTo(200);
    }

    @Test
    void rateLimitsPatchAndDeleteOnTransactionItemRoutesAndBypassesOptions() throws Exception {
        UUID userId = UUID.randomUUID();
        authenticate(userId, "mutations@finora.app");
        String itemPath = "/api/v1/transactions/" + UUID.randomUUID();

        // Share 3-request mutation quota across POST, PATCH, and DELETE
        MockHttpServletResponse postRes = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest("POST", "/api/v1/transactions"), postRes, new MockFilterChain());
        assertThat(postRes.getStatus()).isEqualTo(200);

        MockHttpServletResponse patchRes = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest("PATCH", itemPath), patchRes, new MockFilterChain());
        assertThat(patchRes.getStatus()).isEqualTo(200);

        MockHttpServletResponse deleteRes = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest("DELETE", itemPath), deleteRes, new MockFilterChain());
        assertThat(deleteRes.getStatus()).isEqualTo(200);

        // 4th mutation on item route must return 429
        MockHttpServletResponse blockedDeleteRes = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest("DELETE", itemPath), blockedDeleteRes, new MockFilterChain());
        assertThat(blockedDeleteRes.getStatus()).isEqualTo(429);
        assertThat(blockedDeleteRes.getHeader("Retry-After")).isNotBlank();

        // OPTIONS preflight is never rate-limited
        MockHttpServletResponse optionsRes = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest("OPTIONS", itemPath), optionsRes, new MockFilterChain());
        assertThat(optionsRes.getStatus()).isEqualTo(200);
    }

    @Test
    void validatesRateLimitPropertiesAndMaxTrackedKeysBoundaries() {
        assertThatThrownBy(() -> new RateLimitProperties(true, 0, 60))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RateLimitProperties(true, -5, 60))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RateLimitProperties(true, 10, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RateLimitFilter(
                new RateLimitProperties(true, 2, 3),
                new ProblemDetailFactory(),
                objectMapper,
                0
        )).isInstanceOf(IllegalArgumentException.class);
    }

    private void authenticate(UUID userId, String email) {
        AuthenticatedUser principal = new AuthenticatedUser(userId, email);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of())
        );
    }
}
