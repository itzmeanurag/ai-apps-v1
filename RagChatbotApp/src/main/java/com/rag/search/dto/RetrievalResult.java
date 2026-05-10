package com.rag.search.dto;

import lombok.Builder;
import lombok.Data;

import java.util.Map;

/**
 * A single retrieved document chunk with its score and metadata.
 */
@Data
@Builder
public class RetrievalResult {

    private String id;
    private String content;
    private double score;
    private Map<String, Object> metadata;
}
