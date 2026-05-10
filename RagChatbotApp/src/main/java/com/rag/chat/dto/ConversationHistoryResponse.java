package com.rag.chat.dto;

import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
@Builder
public class ConversationHistoryResponse {

    private String sessionId;
    private List<Map<String, String>> exchanges;
    private String summary;
    private List<String> keyFacts;
}
