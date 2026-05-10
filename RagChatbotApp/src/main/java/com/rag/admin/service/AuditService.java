package com.rag.admin.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rag.admin.entity.AuditLogEntity;
import com.rag.common.config.AppProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Thread-safe JSONL audit logger.
 *
 * <p>FIX: @Async self-invocation bypass — logQuestion() and logAuth() previously
 * called log() on {@code this}, which bypasses the Spring AOP proxy and runs
 * synchronously on the calling thread. Fixed by inlining the entry construction
 * directly in each @Async method instead of delegating to another @Async method.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuditService {

    private final ObjectMapper objectMapper;
    private final AppProperties appProperties;
    private final ReentrantLock writeLock = new ReentrantLock();

    /**
     * Generic async audit log entry.
     */
    @Async("ragTaskExecutor")
    public void log(String event, String userId, String role, Map<String, Object> extras) {
        writeEntry(buildEntry(event, userId, role, extras));
    }

    /**
     * FIX: inline entry construction — no self-invocation of log().
     */
    @Async("ragTaskExecutor")
    public void logQuestion(String userId, String role, String question, String sessionId) {
        writeEntry(buildEntry("question_asked", userId, role, Map.of(
                "question", question.length() > 200 ? question.substring(0, 200) : question,
                "sessionId", sessionId
        )));
    }

    /**
     * FIX: inline entry construction — no self-invocation of log().
     */
    @Async("ragTaskExecutor")
    public void logAuth(String event, String userId, String role, boolean success) {
        writeEntry(buildEntry(event, userId, role, Map.of("success", success)));
    }

    public List<AuditLogEntity> getRecentEntries(int limit) {
        Path logFile = Path.of(appProperties.getAudit().getLogFile());
        if (!Files.exists(logFile)) return List.of();

        try {
            List<String> lines = Files.readAllLines(logFile);
            List<AuditLogEntity> entries = new ArrayList<>();
            int start = Math.max(0, lines.size() - limit);
            for (int i = start; i < lines.size(); i++) {
                try {
                    entries.add(objectMapper.readValue(lines.get(i), AuditLogEntity.class));
                } catch (Exception ignored) {}
            }
            return entries;
        } catch (IOException e) {
            log.warn("Failed to read audit log: {}", e.getMessage());
            return List.of();
        }
    }

    // ── Internals ─────────────────────────────────────────────────────────────

    private AuditLogEntity buildEntry(String event, String userId, String role,
                                      Map<String, Object> extras) {
        return AuditLogEntity.builder()
                .id(UUID.randomUUID().toString())
                .timestamp(Instant.now())
                .event(event)
                .userId(userId)
                .role(role)
                .extras(extras)
                .build();
    }

    private void writeEntry(AuditLogEntity entry) {
        writeLock.lock();
        try {
            Path logFile = Path.of(appProperties.getAudit().getLogFile());
            Files.createDirectories(logFile.getParent());
            try (PrintWriter writer = new PrintWriter(new FileWriter(logFile.toFile(), true))) {
                writer.println(objectMapper.writeValueAsString(entry));
            }
        } catch (IOException e) {
            log.error("Failed to write audit entry: {}", e.getMessage());
        } finally {
            writeLock.unlock();
        }
    }
}
