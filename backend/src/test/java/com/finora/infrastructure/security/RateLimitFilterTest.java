package com.finora.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.finora.infrastructure.web.ProblemDetailFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.json.ProblemDetailJacksonMixin;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RateLimitFilterTest {

    private ObjectMapper objectMapper;
    private RateLimitFilter filter;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        objectMapper.addMixIn(ProblemDetail.class, ProblemDetailJacksonMixin.class);
        RateLimitProperties properties = new RateLimitProperties(true, 2);
        filter = new RateLimitFilter(properties, new ProblemDetailFactory(), objectMapper);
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
                new RateLimitProperties(true, 2),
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
                new RateLimitProperties(false, 1),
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
    void validatesRateLimitPropertiesAndMaxTrackedKeysBoundaries() {
        assertThatThrownBy(() -> new RateLimitProperties(true, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RateLimitProperties(true, -5))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RateLimitFilter(
                new RateLimitProperties(true, 2),
                new ProblemDetailFactory(),
                objectMapper,
                0
        )).isInstanceOf(IllegalArgumentException.class);
    }
}
