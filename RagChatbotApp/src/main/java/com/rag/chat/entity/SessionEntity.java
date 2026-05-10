package com.rag.chat.entity;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Conversation session with 3-layer memory (buffer + summary + facts).
 * Persisted as JSON files in the sessions directory.
 */
@Data
@Builder
public class SessionEntity {

    private String sessionId;

    @Builder.Default
    private List<Exchange> buffer = new ArrayList<>();

    @Builder.Default
    private String summary = "";

    @Builder.Default
    private List<String> keyFacts = new ArrayList<>();

    @Builder.Default
    private Instant createdAt = Instant.now();

    @Builder.Default
    private Instant updatedAt = Instant.now();

    /**
     * A single user/assistant exchange in the buffer layer.
     */
    @Data
    @Builder
    public static class Exchange {
        private String  user;
        private String  assistant;
        private Instant timestamp;
    }
}
