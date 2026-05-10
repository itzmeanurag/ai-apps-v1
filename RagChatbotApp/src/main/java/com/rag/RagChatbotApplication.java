package com.rag;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * RAG Chatbot Application — Java 21 + Spring Boot 3.5 + Spring AI 1.0
 *
 * <p>Production-grade Retrieval-Augmented Generation chatbot with:
 * <ul>
 *   <li>Hybrid search (BM25 + ChromaDB vector + RRF + re-ranking)</li>
 *   <li>3-layer conversation memory (buffer + summary + facts)</li>
 *   <li>Enterprise guardrails (6-category safety + PII detection)</li>
 *   <li>JWT stateless security with RBAC</li>
 *   <li>MCP server with ReAct pattern tool calling</li>
 *   <li>Resilience4j circuit breaker + rate limiting</li>
 *   <li>Micrometer Prometheus + OpenTelemetry observability</li>
 * </ul>
 */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableCaching
@EnableAsync
@EnableScheduling
public class RagChatbotApplication {

    public static void main(String[] args) {
        SpringApplication.run(RagChatbotApplication.class, args);
    }
}
