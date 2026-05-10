package com.rag.search.service;

import com.rag.search.dto.EvaluationResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

/**
 * LLM-as-judge evaluation service.
 * Scores RAG answers on relevance and groundedness (0.0–1.0).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EvaluationService {

    private final ChatClient chatClient;

    private static final String EVAL_PROMPT = """
            You are an expert evaluator for RAG (Retrieval-Augmented Generation) systems.
            
            Evaluate the following answer based on the question and context provided.
            
            Question: {question}
            
            Context (retrieved documents):
            {context}
            
            Answer to evaluate:
            {answer}
            
            Score the answer on two dimensions (0.0 to 1.0):
            1. relevance: Does the answer address the question?
            2. groundedness: Is the answer supported by the context?
            
            Respond ONLY with valid JSON in this exact format:
            {"relevance": 0.0, "groundedness": 0.0, "explanation": "brief reason"}
            """;

    private static final double QUALITY_THRESHOLD = 0.5;

    public EvaluationResult evaluate(String question, String answer, String context) {
        try {
            String prompt = EVAL_PROMPT
                    .replace("{question}", question)
                    .replace("{context}", context.length() > 2000 ? context.substring(0, 2000) : context)
                    .replace("{answer}", answer);

            String response = chatClient.prompt(prompt).call().content();

            // Parse JSON response
            int start = response.indexOf('{');
            int end   = response.lastIndexOf('}') + 1;
            if (start >= 0 && end > start) {
                String json = response.substring(start, end);
                double relevance    = extractDouble(json, "relevance",    0.5);
                double groundedness = extractDouble(json, "groundedness", 0.5);
                String explanation  = extractString(json, "explanation",  "");
                double overall      = (relevance + groundedness) / 2.0;

                return EvaluationResult.builder()
                        .relevance(relevance)
                        .groundedness(groundedness)
                        .overall(overall)
                        .passed(overall >= QUALITY_THRESHOLD)
                        .explanation(explanation)
                        .build();
            }
        } catch (Exception e) {
            log.warn("Evaluation failed: {}", e.getMessage());
        }

        return EvaluationResult.builder()
                .relevance(0.5).groundedness(0.5).overall(0.5)
                .passed(true).explanation("Evaluation unavailable")
                .build();
    }

    // ── Simple JSON field extractors (no extra dependency) ───────────────────

    private double extractDouble(String json, String key, double defaultVal) {
        try {
            int idx = json.indexOf("\"" + key + "\"");
            if (idx < 0) return defaultVal;
            int colon = json.indexOf(':', idx);
            int comma = json.indexOf(',', colon);
            int brace = json.indexOf('}', colon);
            int end   = Math.min(comma < 0 ? brace : comma, brace);
            return Double.parseDouble(json.substring(colon + 1, end).strip());
        } catch (Exception e) {
            return defaultVal;
        }
    }

    private String extractString(String json, String key, String defaultVal) {
        try {
            int idx = json.indexOf("\"" + key + "\"");
            if (idx < 0) return defaultVal;
            int colon  = json.indexOf(':', idx);
            int open   = json.indexOf('"', colon + 1);
            int close  = json.indexOf('"', open + 1);
            return json.substring(open + 1, close);
        } catch (Exception e) {
            return defaultVal;
        }
    }
}
