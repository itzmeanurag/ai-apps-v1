package com.rag.search.service;

import com.rag.common.config.AppProperties;
import com.rag.search.dto.RetrievalResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Hybrid retrieval: BM25 keyword search + ChromaDB vector search fused via RRF.
 *
 * <p>Mirrors Python HybridRetriever:
 * <ul>
 *   <li>setDocuments / addDocuments — build BM25 index</li>
 *   <li>search(query, topK) — BM25 + vector + RRF</li>
 * </ul>
 *
 * <p>Fix: Spring AI 1.0 uses {@code Document.getContent()} not {@code getText()}.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RetrievalService {

    private final VectorStore vectorStore;
    private final AppProperties appProperties;

    // ── BM25 in-memory index ──────────────────────────────────────────────────
    private final List<Document> bm25Corpus = new CopyOnWriteArrayList<>();
    private final List<Map<String, Integer>> termFrequencies = new CopyOnWriteArrayList<>();
    private final Map<String, Integer> documentFrequency = new HashMap<>();
    private double avgDocLength = 0.0;

    private static final double K1 = 1.5;
    private static final double B  = 0.75;

    // ── Index management ──────────────────────────────────────────────────────

    public synchronized void setDocuments(List<Document> documents) {
        bm25Corpus.clear();
        termFrequencies.clear();
        documentFrequency.clear();
        addDocuments(documents);
    }

    public synchronized void addDocuments(List<Document> documents) {
        for (Document doc : documents) {
            bm25Corpus.add(doc);
            // FIX: Spring AI 1.0 — getContent() not getText()
            Map<String, Integer> tf = computeTermFrequency(doc.getContent());
            termFrequencies.add(tf);
            for (String term : tf.keySet()) {
                documentFrequency.merge(term, 1, Integer::sum);
            }
        }
        avgDocLength = bm25Corpus.stream()
                .mapToInt(d -> tokenize(d.getContent()).size())
                .average().orElse(1.0);
        log.debug("BM25 index updated: {} documents", bm25Corpus.size());
    }

    // ── Main search ───────────────────────────────────────────────────────────

    public List<RetrievalResult> search(String query, int topK) {
        AppProperties.Retrieval cfg = appProperties.getRetrieval();

        List<RetrievalResult> bm25Results   = bm25Search(query, topK);
        List<RetrievalResult> vectorResults = vectorSearch(query, topK);

        List<RetrievalResult> fused;
        if (!bm25Results.isEmpty() && !vectorResults.isEmpty()) {
            fused = reciprocalRankFusion(List.of(bm25Results, vectorResults), cfg.getRrfK());
        } else if (!vectorResults.isEmpty()) {
            fused = vectorResults;
        } else {
            fused = bm25Results;
        }

        int limit = Math.min(topK, fused.size());
        return fused.subList(0, limit);
    }

    public List<RetrievalResult> search(String query) {
        return search(query, appProperties.getRetrieval().getTopK());
    }

    // ── BM25 ──────────────────────────────────────────────────────────────────

    private List<RetrievalResult> bm25Search(String query, int topK) {
        if (bm25Corpus.isEmpty()) return List.of();

        List<String> queryTokens = tokenize(query);
        int N = bm25Corpus.size();
        double[] scores = new double[N];

        for (int i = 0; i < N; i++) {
            Map<String, Integer> tf = termFrequencies.get(i);
            int dl = tf.values().stream().mapToInt(Integer::intValue).sum();
            double score = 0.0;
            for (String token : queryTokens) {
                int tfVal = tf.getOrDefault(token, 0);
                if (tfVal == 0) continue;
                int df = documentFrequency.getOrDefault(token, 0);
                double idf = Math.log((N - df + 0.5) / (df + 0.5) + 1);
                double num = tfVal * (K1 + 1);
                double den = tfVal + K1 * (1 - B + B * dl / avgDocLength);
                score += idf * (num / den);
            }
            scores[i] = score;
        }

        Integer[] indices = new Integer[N];
        for (int i = 0; i < N; i++) indices[i] = i;
        Arrays.sort(indices, (a, b) -> Double.compare(scores[b], scores[a]));

        List<RetrievalResult> results = new ArrayList<>();
        for (int i = 0; i < Math.min(topK, N); i++) {
            int idx = indices[i];
            Document doc = bm25Corpus.get(idx);
            // FIX: getContent() not getText()
            results.add(RetrievalResult.builder()
                    .id(doc.getId())
                    .content(doc.getContent())
                    .score(scores[idx])
                    .metadata(doc.getMetadata())
                    .build());
        }
        return results;
    }

    // ── Vector search ─────────────────────────────────────────────────────────

    private List<RetrievalResult> vectorSearch(String query, int topK) {
        try {
            List<Document> docs = vectorStore.similaritySearch(
                    SearchRequest.builder().query(query).topK(topK).build()
            );
            List<RetrievalResult> results = new ArrayList<>();
            for (int i = 0; i < docs.size(); i++) {
                Document doc = docs.get(i);
                // FIX: getContent() not getText()
                results.add(RetrievalResult.builder()
                        .id(doc.getId())
                        .content(doc.getContent())
                        .score(1.0 - (i * 0.05))
                        .metadata(doc.getMetadata())
                        .build());
            }
            return results;
        } catch (Exception e) {
            log.warn("Vector search failed: {}", e.getMessage());
            return List.of();
        }
    }

    // ── Reciprocal Rank Fusion ────────────────────────────────────────────────

    private List<RetrievalResult> reciprocalRankFusion(List<List<RetrievalResult>> rankedLists, int k) {
        Map<String, Double> rrfScores = new HashMap<>();
        Map<String, RetrievalResult> docMap = new HashMap<>();

        for (List<RetrievalResult> ranked : rankedLists) {
            for (int rank = 0; rank < ranked.size(); rank++) {
                RetrievalResult doc = ranked.get(rank);
                String id = doc.getId() != null
                        ? doc.getId()
                        : doc.getContent().substring(0, Math.min(50, doc.getContent().length()));
                rrfScores.merge(id, 1.0 / (k + rank + 1), Double::sum);
                docMap.put(id, doc);
            }
        }

        return rrfScores.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .map(e -> {
                    RetrievalResult r = docMap.get(e.getKey());
                    return RetrievalResult.builder()
                            .id(r.getId()).content(r.getContent())
                            .score(e.getValue()).metadata(r.getMetadata())
                            .build();
                })
                .toList();
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private List<String> tokenize(String text) {
        if (text == null || text.isBlank()) return List.of();
        return Arrays.asList(text.toLowerCase().split("\\s+"));
    }

    private Map<String, Integer> computeTermFrequency(String text) {
        Map<String, Integer> tf = new HashMap<>();
        for (String token : tokenize(text)) {
            tf.merge(token, 1, Integer::sum);
        }
        return tf;
    }
}
