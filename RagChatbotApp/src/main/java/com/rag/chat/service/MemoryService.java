package com.rag.chat.service;

import com.rag.chat.entity.SessionEntity;
import com.rag.chat.repository.SessionRepository;
import com.rag.common.config.AppProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 3-layer conversation memory service.
 *
 * <p>Mirrors Python MemoryBank:
 * <ul>
 *   <li>Layer 1 — Buffer: last N exchanges (full detail)</li>
 *   <li>Layer 2 — Summary: LLM-compressed older exchanges</li>
 *   <li>Layer 3 — Facts: extracted key facts</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MemoryService {

    private final SessionRepository sessionRepository;
    private final AppProperties appProperties;
    private final ChatClient chatClient;

    // ── Public API ────────────────────────────────────────────────────────────

    public void addExchange(String sessionId, String userMessage, String assistantMessage) {
        AppProperties.Memory cfg = appProperties.getMemory();
        SessionEntity session = loadOrCreate(sessionId);

        session.getBuffer().add(SessionEntity.Exchange.builder()
                .user(userMessage)
                .assistant(assistantMessage)
                .timestamp(Instant.now())
                .build());

        if (session.getBuffer().size() > cfg.getBufferSize()) {
            compressBuffer(session);
        }

        sessionRepository.save(session);
    }

    /**
     * Returns all memory layers as a map for prompt injection.
     * Keys: history, summary, facts, totalExchanges, hasSummary
     */
    public Map<String, Object> getContext(String sessionId) {
        SessionEntity session = loadOrCreate(sessionId);

        StringBuilder history = new StringBuilder();
        for (SessionEntity.Exchange ex : session.getBuffer()) {
            history.append("User: ").append(ex.getUser()).append("\n");
            history.append("Assistant: ").append(ex.getAssistant()).append("\n");
        }

        String facts = session.getKeyFacts().isEmpty() ? "" :
                session.getKeyFacts().stream()
                        .map(f -> "- " + f)
                        .reduce("", (a, b) -> a + "\n" + b);

        return Map.of(
                "history",        history.toString().strip(),
                "summary",        session.getSummary(),
                "facts",          facts,
                "totalExchanges", session.getBuffer().size(),
                "hasSummary",     !session.getSummary().isBlank()
        );
    }

    public List<String> listSessions() {
        return sessionRepository.findAllSessionIds();
    }

    public void deleteSession(String sessionId) {
        sessionRepository.deleteById(sessionId);
    }

    public Map<String, Object> getSessionStats(String sessionId) {
        SessionEntity session = loadOrCreate(sessionId);
        return Map.of(
                "sessionId",      sessionId,
                "bufferSize",     session.getBuffer().size(),
                "hasSummary",     !session.getSummary().isBlank(),
                "keyFactsCount",  session.getKeyFacts().size(),
                "keyFacts",       session.getKeyFacts(),
                "createdAt",      session.getCreatedAt().toString(),
                "updatedAt",      session.getUpdatedAt().toString()
        );
    }

    // ── Buffer compression ────────────────────────────────────────────────────

    private void compressBuffer(SessionEntity session) {
        AppProperties.Memory cfg = appProperties.getMemory();
        int threshold = cfg.getSummaryThreshold();

        List<SessionEntity.Exchange> toCompress = new ArrayList<>(session.getBuffer().subList(0, threshold));
        session.getBuffer().subList(0, threshold).clear();

        StringBuilder conversation = new StringBuilder();
        for (SessionEntity.Exchange ex : toCompress) {
            conversation.append("User: ").append(ex.getUser()).append("\n");
            conversation.append("Assistant: ").append(ex.getAssistant()).append("\n");
        }

        try {
            String summaryPrompt = buildSummaryPrompt(session.getSummary(), conversation.toString());
            String newSummary = chatClient.prompt(summaryPrompt).call().content();
            session.setSummary(newSummary != null ? newSummary.strip() : session.getSummary());

            extractFacts(session, conversation.toString(), cfg.getMaxKeyFacts());
        } catch (Exception e) {
            log.warn("Memory compression failed: {}", e.getMessage());
            // Fallback: keep rolling text
            String combined = session.getSummary() + "\n" + conversation;
            session.setSummary(combined.length() > 1000 ? combined.substring(combined.length() - 1000) : combined);
        }
    }

    private void extractFacts(SessionEntity session, String conversation, int maxFacts) {
        try {
            String prompt = """
                    Extract key facts from this conversation as a JSON array of strings.
                    Focus on: names, decisions, preferences, important numbers.
                    Return ONLY a JSON array like: ["fact1", "fact2"]
                    
                    Conversation:
                    """ + conversation;

            String response = chatClient.prompt(prompt).call().content();
            if (response == null) return;

            int start = response.indexOf('[');
            int end   = response.lastIndexOf(']') + 1;
            if (start >= 0 && end > start) {
                // Simple array parse without extra dependency
                String arrayStr = response.substring(start + 1, end - 1);
                for (String item : arrayStr.split(",")) {
                    String fact = item.strip().replaceAll("^\"|\"$", "");
                    if (!fact.isBlank() && !session.getKeyFacts().contains(fact)) {
                        session.getKeyFacts().add(fact);
                    }
                }
                if (session.getKeyFacts().size() > maxFacts) {
                    session.setKeyFacts(new ArrayList<>(
                            session.getKeyFacts().subList(session.getKeyFacts().size() - maxFacts,
                                    session.getKeyFacts().size())));
                }
            }
        } catch (Exception e) {
            log.debug("Fact extraction failed: {}", e.getMessage());
        }
    }

    private String buildSummaryPrompt(String existingSummary, String newConversation) {
        if (existingSummary.isBlank()) {
            return "Summarize this conversation concisely in 2-3 sentences:\n\n" + newConversation;
        }
        return "Update this existing summary with the new conversation. Keep it concise (3-4 sentences).\n\n" +
               "Existing summary:\n" + existingSummary + "\n\n" +
               "New conversation:\n" + newConversation;
    }

    private SessionEntity loadOrCreate(String sessionId) {
        return sessionRepository.findById(sessionId)
                .orElse(SessionEntity.builder().sessionId(sessionId).build());
    }
}
