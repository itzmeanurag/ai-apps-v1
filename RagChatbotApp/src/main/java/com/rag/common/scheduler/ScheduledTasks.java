package com.rag.common.scheduler;

import com.rag.chat.service.MemoryService;
import com.rag.common.config.AppProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * Scheduled maintenance tasks.
 *
 * <ul>
 *   <li>Session cleanup — daily at 02:00, removes sessions older than configured age</li>
 *   <li>Health logging — every 5 minutes, logs application health metrics</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ScheduledTasks {

    private final MemoryService memoryService;
    private final AppProperties appProperties;

    /**
     * Daily session cleanup at 02:00 AM.
     * Removes JSON session files older than app.memory.session-age-days.
     */
    @Scheduled(cron = "0 0 2 * * *")
    public void cleanupOldSessions() {
        log.info("Running scheduled session cleanup...");
        try {
            int maxAgeDays = appProperties.getMemory().getSessionAgeDays();
            java.util.List<String> allSessions = memoryService.listSessions();
            int deleted = 0;

            java.time.Instant cutoff = Instant.now()
                    .minus(maxAgeDays, java.time.temporal.ChronoUnit.DAYS);

            for (String sessionId : allSessions) {
                try {
                    java.util.Map<String, Object> stats = memoryService.getSessionStats(sessionId);
                    String updatedAt = (String) stats.get("updatedAt");
                    if (updatedAt != null && Instant.parse(updatedAt).isBefore(cutoff)) {
                        memoryService.deleteSession(sessionId);
                        deleted++;
                    }
                } catch (Exception e) {
                    log.debug("Could not check session {}: {}", sessionId, e.getMessage());
                }
            }
            log.info("Session cleanup complete: deleted={} total={}", deleted, allSessions.size());
        } catch (Exception e) {
            log.error("Session cleanup failed: {}", e.getMessage());
        }
    }

    /**
     * Health logging every 5 minutes.
     */
    @Scheduled(fixedDelay = 300_000, initialDelay = 60_000)
    public void logHealthStatus() {
        int sessionCount = memoryService.listSessions().size();
        log.info("Health check: activeSessions={} timestamp={}", sessionCount, Instant.now());
    }
}
