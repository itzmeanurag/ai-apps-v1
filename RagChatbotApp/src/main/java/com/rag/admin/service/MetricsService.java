package com.rag.admin.service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Thread-safe metrics tracker using AtomicInteger counters + Micrometer.
 * Mirrors Python MetricsTracker.
 */
@Slf4j
@Service
public class MetricsService {

    private final AtomicInteger totalRequests  = new AtomicInteger(0);
    private final AtomicInteger errorCount     = new AtomicInteger(0);
    private final AtomicInteger cacheHits      = new AtomicInteger(0);
    private final AtomicLong    totalLatencyMs = new AtomicLong(0);

    private final Counter requestCounter;
    private final Counter errorCounter;
    private final Timer   requestTimer;

    public MetricsService(MeterRegistry registry) {
        this.requestCounter = Counter.builder("rag.requests.total")
                .description("Total RAG chat requests")
                .register(registry);
        this.errorCounter = Counter.builder("rag.requests.errors")
                .description("Total RAG chat errors")
                .register(registry);
        this.requestTimer = Timer.builder("rag.request.duration")
                .description("RAG request duration")
                .register(registry);
    }

    public void recordRequest(long latencyMs, boolean isError, boolean isCacheHit) {
        totalRequests.incrementAndGet();
        totalLatencyMs.addAndGet(latencyMs);
        requestCounter.increment();

        if (isError) {
            errorCount.incrementAndGet();
            errorCounter.increment();
        }
        if (isCacheHit) {
            cacheHits.incrementAndGet();
        }
    }

    public Map<String, Object> getSummary() {
        int total  = totalRequests.get();
        int errors = errorCount.get();
        int hits   = cacheHits.get();
        long totalMs = totalLatencyMs.get();

        return Map.of(
                "totalRequests",  total,
                "errorCount",     errors,
                "errorRate",      total > 0 ? (double) errors / total : 0.0,
                "cacheHits",      hits,
                "cacheHitRate",   total > 0 ? (double) hits / total : 0.0,
                "avgLatencyMs",   total > 0 ? (double) totalMs / total : 0.0
        );
    }
}
