package com.rag.chat.dto;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;

@Data
@Builder
public class SessionResponse {

    private String  sessionId;
    private int     exchangeCount;
    private boolean hasSummary;
    private int     factCount;
    private Instant createdAt;
    private Instant updatedAt;
}
