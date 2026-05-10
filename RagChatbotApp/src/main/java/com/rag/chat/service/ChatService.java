package com.rag.chat.service;

import com.rag.chat.dto.ChatResponse;
import com.rag.chat.dto.QuestionRequest;
import com.rag.guardrail.dto.SafetyCheckResult;
import com.rag.guardrail.service.GuardrailService;
import com.rag.search.dto.EvaluationResult;
import com.rag.search.dto.RetrievalResult;
import com.rag.search.service.EvaluationService;
import com.rag.search.service.RetrievalService;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Full RAG pipeline service.
 *
 * <p>Pipeline: sanitize → guardrail → retrieve → build prompt → generate → evaluate → memory
 *
 * <p>FIX: removed unused {@code @Cacheable} import.
 * FIX: {@code @CircuitBreaker} fallback method signature matches exactly
 * (same params + Throwable as last arg).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChatService {

    private final ChatClient chatClient;
    private final RetrievalService retrievalService;
    private final EvaluationService evaluationService;
    private final GuardrailService guardrailService;
    private final MemoryService memoryService;

    private static final String RAG_SYSTEM_PROMPT = """
            You are a helpful AI assistant for ACME Corporation.
            Answer questions based ONLY on the provided context documents.
            If the context does not contain enough information, say so clearly.
            Be concise, accurate, and professional.
            """;

    private static final String RAG_USER_PROMPT = """
            Context documents:
            {context}

            {memorySection}

            Question: {question}

            Answer based on the context above:
            """;

    // ── Main ask pipeline ─────────────────────────────────────────────────────

    @CircuitBreaker(name = "ollama", fallbackMethod = "fallbackAsk")
    @Retry(name = "ollama")
    public ChatResponse ask(QuestionRequest request, String userId) {
        long start = System.currentTimeMillis();

        String sessionId = request.getSessionId() != null
                ? request.getSessionId()
                : "sess-" + userId + "-" + UUID.randomUUID().toString().substring(0, 8);

        // 1. Sanitize
        String sanitized = guardrailService.sanitizeInput(request.getMessage());

        // 2. Input guardrail
        SafetyCheckResult inputCheck = guardrailService.checkInput(sanitized);
        if (inputCheck.isBlocked()) {
            log.warn("Input blocked for session={}: {}", sessionId, inputCheck.getMessage());
            return ChatResponse.builder()
                    .answer("I can't help with that. " + inputCheck.getMessage())
                    .sessionId(sessionId)
                    .sources(List.of())
                    .blocked(true)
                    .latencyMs(System.currentTimeMillis() - start)
                    .build();
        }

        String effectiveQuery = inputCheck.getCleanedText() != null
                ? inputCheck.getCleanedText() : sanitized;

        // 3. Retrieve
        List<RetrievalResult> docs = retrievalService.search(effectiveQuery);
        double confidence = docs.isEmpty() ? 0.0
                : docs.stream().mapToDouble(RetrievalResult::getScore).average().orElse(0.0);

        String context = docs.stream()
                .map(RetrievalResult::getContent)
                .reduce("", (a, b) -> a + "\n\n---\n\n" + b);

        if (context.isBlank()) {
            context = "No relevant documents found in the knowledge base.";
        }

        // 4. Build prompt with memory
        Map<String, Object> memCtx = memoryService.getContext(sessionId);
        String memorySection = buildMemorySection(memCtx);
        String userPrompt = RAG_USER_PROMPT
                .replace("{context}", context)
                .replace("{memorySection}", memorySection)
                .replace("{question}", effectiveQuery);

        // 5. Generate
        String answer = chatClient.prompt()
                .system(RAG_SYSTEM_PROMPT)
                .user(userPrompt)
                .call()
                .content();

        if (answer == null) answer = "I was unable to generate a response. Please try again.";

        // 6. Output guardrail
        SafetyCheckResult outputCheck = guardrailService.checkOutput(answer);
        if (!outputCheck.isSafe() && outputCheck.getCleanedText() != null) {
            answer = outputCheck.getCleanedText();
        }

        // 7. Evaluate
        EvaluationResult quality = null;
        if (!docs.isEmpty()) {
            quality = evaluationService.evaluate(effectiveQuery, answer, context);
            if (!quality.isPassed()) {
                answer = "I wasn't able to find a reliable answer. Please try rephrasing your question.";
            }
        }

        // 8. Update memory
        memoryService.addExchange(sessionId, request.getMessage(), answer);

        long latency = System.currentTimeMillis() - start;
        log.info("RAG pipeline complete: session={} docs={} latency={}ms", sessionId, docs.size(), latency);

        return ChatResponse.builder()
                .answer(answer)
                .sessionId(sessionId)
                .sources(docs)
                .quality(quality)
                .cached(false)
                .blocked(false)
                .confidence(Math.min(1.0, Math.max(0.0, confidence)))
                .latencyMs(latency)
                .build();
    }

    // ── Circuit breaker fallback ──────────────────────────────────────────────
    // FIX: signature must exactly match ask() params + Throwable as last arg

    public ChatResponse fallbackAsk(QuestionRequest request, String userId, Throwable t) {
        log.error("RAG pipeline circuit breaker triggered for user={}: {}", userId, t.getMessage());
        return ChatResponse.builder()
                .answer("The AI service is temporarily unavailable. Please try again in a moment.")
                .sessionId(request.getSessionId() != null ? request.getSessionId() : "fallback")
                .sources(List.of())
                .blocked(false)
                .latencyMs(0L)
                .build();
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private String buildMemorySection(Map<String, Object> memCtx) {
        StringBuilder sb = new StringBuilder();
        String history = (String) memCtx.get("history");
        String summary = (String) memCtx.get("summary");
        String facts   = (String) memCtx.get("facts");

        if (history != null && !history.isBlank()) {
            sb.append("Recent conversation:\n").append(history).append("\n\n");
        }
        if (summary != null && !summary.isBlank()) {
            sb.append("Conversation summary:\n").append(summary).append("\n\n");
        }
        if (facts != null && !facts.isBlank()) {
            sb.append("Key facts:\n").append(facts).append("\n\n");
        }
        return sb.toString().strip();
    }
}
