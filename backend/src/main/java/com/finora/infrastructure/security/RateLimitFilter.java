package com.finora.infrastructure.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.finora.infrastructure.web.ProblemDetailFactory;
import com.finora.infrastructure.web.ProblemDetailFactory.ProblemSpec;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final String AUTH_PATH_PREFIX = "/api/v1/auth/";
    private static final String TRANSACTIONS_PATH = "/api/v1/transactions";
    private static final String TRANSACTIONS_PATH_PREFIX = "/api/v1/transactions/";
    private static final int DEFAULT_MAX_TRACKED_KEYS = 10_000;

    private final RateLimitProperties properties;
    private final ProblemDetailFactory problemDetailFactory;
    private final ObjectMapper objectMapper;
    private final Map<String, Bucket> buckets;

    @Autowired
    public RateLimitFilter(
            RateLimitProperties properties,
            ProblemDetailFactory problemDetailFactory,
            ObjectMapper objectMapper
    ) {
        this(properties, problemDetailFactory, objectMapper, DEFAULT_MAX_TRACKED_KEYS);
    }

    RateLimitFilter(
            RateLimitProperties properties,
            ProblemDetailFactory problemDetailFactory,
            ObjectMapper objectMapper,
            int maxTrackedKeys
    ) {
        if (maxTrackedKeys <= 0) {
            throw new IllegalArgumentException("maxTrackedKeys must be positive.");
        }
        this.properties = properties;
        this.problemDetailFactory = problemDetailFactory;
        this.objectMapper = objectMapper;
        this.buckets = new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Bucket> eldest) {
                return size() > maxTrackedKeys;
            }
        };
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!properties.enabled() || "OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String path = request.getRequestURI();
        if (path == null) {
            return true;
        }
        if (isAuthPath(path)) {
            return false;
        }
        return !(isTransactionPath(path) && isMutationMethod(request.getMethod()));
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        BucketTarget target = resolveBucketTarget(request);
        if (target == null) {
            filterChain.doFilter(request, response);
            return;
        }

        Bucket bucket = resolveBucket(target.key(), target.requestsPerMinute());
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
        if (probe.isConsumed()) {
            filterChain.doFilter(request, response);
            return;
        }

        long retryAfterSeconds = Math.max(1L, TimeUnit.NANOSECONDS.toSeconds(probe.getNanosToWaitForRefill()) + 1L);
        writeRateLimitExceeded(request, response, retryAfterSeconds);
    }

    public void resetBuckets() {
        synchronized (buckets) {
            buckets.clear();
        }
    }

    private BucketTarget resolveBucketTarget(HttpServletRequest request) {
        String path = request.getRequestURI();
        if (isAuthPath(path)) {
            return new BucketTarget(resolveAuthBucketKey(request), properties.authRequestsPerMinute());
        }
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof AuthenticatedUser user)) {
            return null;
        }
        return new BucketTarget("tx:" + user.userId(), properties.transactionMutationsPerMinute());
    }

    private Bucket resolveBucket(String key, int requestsPerMinute) {
        synchronized (buckets) {
            return buckets.computeIfAbsent(key, ignored -> createBucket(requestsPerMinute));
        }
    }

    private Bucket createBucket(int requestsPerMinute) {
        Bandwidth limit = Bandwidth.builder()
                .capacity(requestsPerMinute)
                .refillGreedy(requestsPerMinute, Duration.ofMinutes(1))
                .build();
        return Bucket.builder().addLimit(limit).build();
    }

    private String resolveAuthBucketKey(HttpServletRequest request) {
        // Uses getRemoteAddr() without trusting raw X-Forwarded-For; behind a trusted proxy/LB,
        // enable server.forward-headers-strategy=framework (or native) so Spring/Tomcat resolves the client IP safely.
        String remoteAddr = request.getRemoteAddr();
        String clientIp = (remoteAddr != null && !remoteAddr.isBlank()) ? remoteAddr : "unknown";
        String path = request.getRequestURI() != null ? request.getRequestURI() : "";
        return "auth:" + clientIp + ":" + path;
    }

    private static boolean isAuthPath(String path) {
        return path != null && path.startsWith(AUTH_PATH_PREFIX);
    }

    private static boolean isTransactionPath(String path) {
        return TRANSACTIONS_PATH.equals(path) || path.startsWith(TRANSACTIONS_PATH_PREFIX);
    }

    private static boolean isMutationMethod(String method) {
        return "POST".equalsIgnoreCase(method)
                || "PUT".equalsIgnoreCase(method)
                || "PATCH".equalsIgnoreCase(method)
                || "DELETE".equalsIgnoreCase(method);
    }

    private void writeRateLimitExceeded(
            HttpServletRequest request,
            HttpServletResponse response,
            long retryAfterSeconds
    ) throws IOException {
        ProblemDetail problem = problemDetailFactory.create(
                new ProblemSpec(
                        HttpStatus.TOO_MANY_REQUESTS,
                        "rate-limit-exceeded",
                        "RATE_LIMIT_EXCEEDED",
                        "Muitas requisições",
                        "Limite de requisições excedido. Tente novamente em instantes."
                ),
                request
        );
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfterSeconds));
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getWriter(), problem);
    }

    private record BucketTarget(String key, int requestsPerMinute) {
    }
}
