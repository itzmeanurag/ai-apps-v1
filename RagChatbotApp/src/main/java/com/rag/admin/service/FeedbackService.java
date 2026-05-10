package com.rag.admin.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rag.admin.dto.FeedbackRequest;
import com.rag.admin.entity.FeedbackEntity;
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
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Feedback service — persists user ratings to JSONL for future fine-tuning.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FeedbackService {

    private final ObjectMapper objectMapper;
    private final ReentrantLock writeLock = new ReentrantLock();
    private static final String FEEDBACK_FILE = "./data/feedback.jsonl";

    @Async("ragTaskExecutor")
    public void recordFeedback(FeedbackRequest request, String userId) {
        FeedbackEntity entity = FeedbackEntity.builder()
                .id(UUID.randomUUID().toString())
                .userId(userId)
                .sessionId(request.getSessionId())
                .question(request.getQuestion())
                .answer(request.getAnswer())
                .rating(request.getRating())
                .comment(request.getComment())
                .timestamp(Instant.now())
                .build();

        writeLock.lock();
        try {
            Path file = Path.of(FEEDBACK_FILE);
            Files.createDirectories(file.getParent());
            try (PrintWriter writer = new PrintWriter(new FileWriter(file.toFile(), true))) {
                writer.println(objectMapper.writeValueAsString(entity));
            }
            log.debug("Feedback recorded: id={} rating={}", entity.getId(), entity.getRating());
        } catch (IOException e) {
            log.error("Failed to write feedback: {}", e.getMessage());
        } finally {
            writeLock.unlock();
        }
    }
}
