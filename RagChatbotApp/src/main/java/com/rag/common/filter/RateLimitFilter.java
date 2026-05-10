package com.rag.common.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Global IP-based rate limiter filter.
 *
 * <p>Limits each IP to 120 requests per minute on /api/** paths.
 * Returns HTTP 429 with a JSON error body when exceeded.
 * Sliding window implemented with a per-IP counter + timestamp reset.
 */
@Slf4j
@Component
@Order(3)
public class RateLimitFilter extends OncePerRequestFilter {

    private static final int    MAX_REQUESTS_PER_MINUTE = 120;
    private static final long   WINDOW_MS               = 60_000L;

    private record WindowEntry(AtomicInteger count, long windowStart) {}

    private final Map<String, WindowEntry> ipWindows = new ConcurrentHashMap<>();

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        // Only rate-limit API paths; skip health, actuator, static
        return !path.startsWith("/api/") || path.equals("/api/health");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String ip = getClientIp(request);
        long now = System.currentTimeMillis();

        WindowEntry entry = ipWindows.compute(ip, (k, existing) -> {
            if (existing == null || now - existing.windowStart() > WINDOW_MS) {
                return new WindowEntry(new AtomicInteger(1), now);
            }
            existing.count().incrementAndGet();
            return existing;
        });

        int count = entry.count().get();
        response.setHeader("X-RateLimit-Limit",     String.valueOf(MAX_REQUESTS_PER_MINUTE));
        response.setHeader("X-RateLimit-Remaining", String.valueOf(Math.max(0, MAX_REQUESTS_PER_MINUTE - count)));

        if (count > MAX_REQUESTS_PER_MINUTE) {
            log.warn("Rate limit exceeded for IP={} count={}", ip, count);
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write(
                    "{\"status\":429,\"error\":\"Too Many Requests\"," +
                    "\"message\":\"Rate limit exceeded. Try again in a minute.\"," +
                    "\"timestamp\":\"" + Instant.now() + "\"}"
            );
            return;
        }

        chain.doFilter(request, response);
    }

    private String getClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].strip();
        }
        return request.getRemoteAddr();
    }
}
