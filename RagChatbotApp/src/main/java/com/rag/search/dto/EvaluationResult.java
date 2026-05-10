package com.rag.search.dto;

import lombok.Builder;
import lombok.Data;

/**
 * LLM-as-judge evaluation result for a RAG answer.
 */
@Data
@Builder
public class EvaluationResult {

    private double relevance;
    private double groundedness;
    private double overall;
    private boolean passed;
    private String explanation;
}
