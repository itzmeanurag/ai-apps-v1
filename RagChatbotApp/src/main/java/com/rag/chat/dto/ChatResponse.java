package com.rag.chat.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.rag.search.dto.EvaluationResult;
import com.rag.search.dto.RetrievalResult;
import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ChatResponse {

    private String answer;
    private String sessionId;
    private List<RetrievalResult> sources;
    private EvaluationResult quality;
    private boolean cached;
    private boolean blocked;
    private double  confidence;
    private long    latencyMs;
}
