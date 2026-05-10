package com.rag.chat.dto;

import lombok.Builder;
import lombok.Data;

/**
 * A single SSE token chunk for streaming responses.
 */
@Data
@Builder
public class StreamChunk {

    private String token;
    private boolean done;
    private String sessionId;
}
