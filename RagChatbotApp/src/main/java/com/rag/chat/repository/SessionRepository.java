package com.rag.chat.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rag.chat.entity.SessionEntity;
import com.rag.common.config.AppProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Repository;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.Stream;

/**
 * File-based JSON session repository.
 * Each session is stored as {sessionId}.json in the sessions directory.
 * Thread-safe via per-session ReentrantLock.
 */
@Slf4j
@Repository
@RequiredArgsConstructor
public class SessionRepository {

    private final ObjectMapper objectMapper;
    private final AppProperties appProperties;

    private final java.util.concurrent.ConcurrentHashMap<String, ReentrantLock> locks =
            new java.util.concurrent.ConcurrentHashMap<>();

    private Path sessionDir() {
        Path dir = Path.of(appProperties.getMemory().getSessionDir());
        try { Files.createDirectories(dir); } catch (IOException ignored) {}
        return dir;
    }

    private Path sessionPath(String sessionId) {
        return sessionDir().resolve(sessionId + ".json");
    }

    private ReentrantLock lockFor(String sessionId) {
        return locks.computeIfAbsent(sessionId, k -> new ReentrantLock());
    }

    public Optional<SessionEntity> findById(String sessionId) {
        Path path = sessionPath(sessionId);
        if (!Files.exists(path)) return Optional.empty();
        try {
            return Optional.of(objectMapper.readValue(path.toFile(), SessionEntity.class));
        } catch (IOException e) {
            log.warn("Failed to read session {}: {}", sessionId, e.getMessage());
            return Optional.empty();
        }
    }

    public void save(SessionEntity session) {
        ReentrantLock lock = lockFor(session.getSessionId());
        lock.lock();
        try {
            session.setUpdatedAt(java.time.Instant.now());
            objectMapper.writeValue(sessionPath(session.getSessionId()).toFile(), session);
        } catch (IOException e) {
            log.error("Failed to save session {}: {}", session.getSessionId(), e.getMessage());
        } finally {
            lock.unlock();
        }
    }

    public void deleteById(String sessionId) {
        try {
            Files.deleteIfExists(sessionPath(sessionId));
            locks.remove(sessionId);
        } catch (IOException e) {
            log.warn("Failed to delete session {}: {}", sessionId, e.getMessage());
        }
    }

    public List<String> findAllSessionIds() {
        try (Stream<Path> paths = Files.list(sessionDir())) {
            return paths
                    .filter(p -> p.toString().endsWith(".json"))
                    .map(p -> p.getFileName().toString().replace(".json", ""))
                    .toList();
        } catch (IOException e) {
            return List.of();
        }
    }
}
