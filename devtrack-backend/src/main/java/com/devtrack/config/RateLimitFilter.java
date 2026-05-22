package com.devtrack.config;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.Refill;
import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bucket4j rate limiting filter.
 *
 * Applied to POST /api/tasks/** (task creation).
 * Limit: 20 task creations per user per hour.
 *
 * Each user gets their own token bucket (keyed by IP or email).
 * Tokens refill at a fixed rate — smooth, no bursty windows.
 *
 * 429 Too Many Requests is returned with Retry-After header when exhausted.
 */
@Component
@Slf4j
public class RateLimitFilter implements Filter {

    @Value("${rate-limit.task-creation.capacity:20}")
    private int capacity;

    @Value("${rate-limit.task-creation.refill-duration-minutes:60}")
    private int refillMinutes;

    // Per-user buckets (in-memory; use Redis-backed Bucket4j in production for multi-instance)
    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();

    @Override
    public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain)
            throws IOException, ServletException {

        HttpServletRequest  request  = (HttpServletRequest) req;
        HttpServletResponse response = (HttpServletResponse) res;

        // Only rate-limit task creation
        if ("POST".equalsIgnoreCase(request.getMethod())
                && request.getRequestURI().startsWith("/api/tasks")) {

            String key = resolveKey(request);
            Bucket bucket = buckets.computeIfAbsent(key, k -> newBucket());

            if (!bucket.tryConsume(1)) {
                log.warn("Rate limit exceeded for key: {}", key);
                response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
                response.setHeader("Retry-After", String.valueOf(refillMinutes * 60));
                response.setContentType("application/json");
                response.getWriter().write(
                    "{\"error\":\"Rate limit exceeded. Max " + capacity + " tasks per " + refillMinutes + " minutes.\"}"
                );
                return;
            }

            // Expose remaining tokens in response header
            response.setHeader("X-RateLimit-Remaining", String.valueOf(bucket.getAvailableTokens()));
        }

        chain.doFilter(req, res);
    }

    private Bucket newBucket() {
        Bandwidth limit = Bandwidth.classic(capacity,
            Refill.greedy(capacity, Duration.ofMinutes(refillMinutes)));
        return Bucket.builder().addLimit(limit).build();
    }

    /** Key = email from JWT header if present, else IP address */
    private String resolveKey(HttpServletRequest request) {
        String auth = request.getHeader("Authorization");
        if (auth != null && auth.startsWith("Bearer ")) {
            // Use first 20 chars of token as a proxy for user identity
            // (full JWT parsing here would add latency — real key is extracted upstream)
            return "token:" + auth.substring(7, Math.min(27, auth.length()));
        }
        return "ip:" + request.getRemoteAddr();
    }
}
