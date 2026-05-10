package com.rag.chat.controller;

import com.rag.chat.dto.QuestionRequest;
import com.rag.guardrail.service.GuardrailService;
import com.rag.search.service.RetrievalService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import java.util.UUID;

/**
 * POST /api/chat/stream — Server-Sent Events (SSE) streaming response.
 * Returns token-by-token output via Spring AI's reactive streaming API.
 */
@Slf4j
@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class StreamController {

    private final ChatClient chatClient;
    private final RetrievalService retrievalService;
    private final GuardrailService guardrailService;

    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'HR_ADMIN', 'ADMIN')")
    public Flux<String> stream(
            @Valid @RequestBody QuestionRequest request,
            @AuthenticationPrincipal UserDetails user) {

        String sessionId = request.getSessionId() != null
                ? request.getSessionId()
                : "sess-" + user.getUsername() + "-" + UUID.randomUUID().toString().substring(0, 8);

        // Sanitize and guardrail check
        String sanitized = guardrailService.sanitizeInput(request.getMessage());
        var check = guardrailService.checkInput(sanitized);
        if (check.isBlocked()) {
            return Flux.just("I can't help with that. " + check.getMessage());
        }

        String effectiveQuery = check.getCleanedText() != null ? check.getCleanedText() : sanitized;

        // Retrieve context
        var docs = retrievalService.search(effectiveQuery);
        String context = docs.stream()
                .map(d -> d.getContent())
                .reduce("", (a, b) -> a + "\n\n---\n\n" + b);
        if (context.isBlank()) context = "No relevant documents found.";

        final String finalContext = context;
        String userPrompt = "Context:\n" + finalContext + "\n\nQuestion: " + effectiveQuery;

        log.debug("Streaming response for session={}", sessionId);

        return chatClient.prompt()
                .system("You are a helpful AI assistant. Answer based only on the provided context.")
                .user(userPrompt)
                .stream()
                .content();
    }
}
