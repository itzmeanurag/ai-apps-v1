package com.rag.search.dto;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class SearchResponseDto {

    private String query;
    private List<RetrievalResult> results;
    private int totalResults;
    private long latencyMs;
}
