package com.rag.search.controller;

import com.rag.search.dto.SearchRequestDto;
import com.rag.search.dto.SearchResponseDto;
import com.rag.search.service.RetrievalService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * POST /api/search — direct hybrid retrieval without generation.
 */
@RestController
@RequestMapping("/api/search")
@RequiredArgsConstructor
public class SearchController {

    private final RetrievalService retrievalService;

    @PostMapping
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'HR_ADMIN', 'ADMIN')")
    public ResponseEntity<SearchResponseDto> search(@Valid @RequestBody SearchRequestDto request) {
        long start = System.currentTimeMillis();
        var results = retrievalService.search(request.getQuery(), request.getTopK());
        long latency = System.currentTimeMillis() - start;

        return ResponseEntity.ok(SearchResponseDto.builder()
                .query(request.getQuery())
                .results(results)
                .totalResults(results.size())
                .latencyMs(latency)
                .build());
    }
}
