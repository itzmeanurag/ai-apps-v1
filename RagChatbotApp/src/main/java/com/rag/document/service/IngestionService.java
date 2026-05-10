package com.rag.document.service;

import com.rag.common.config.AppProperties;
import com.rag.document.entity.DocumentEntity;
import com.rag.document.repository.DocumentRepository;
import com.rag.search.service.RetrievalService;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.TextReader;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.io.FileSystemResource;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Document ingestion pipeline: load → split → embed → store.
 *
 * <p>@PostConstruct auto-ingests documents from the configured path on startup.
 *
 * <p>Fixes applied:
 * <ul>
 *   <li>TokenTextSplitter: correct constructor (defaultChunkSize, minChunkSizeChars,
 *       minChunkLengthToEmbed, maxNumChunks, keepSeparator) — overlap is not a
 *       constructor arg in Spring AI 1.0; use defaultChunkSize only.</li>
 *   <li>Added ingestFileSynchronous() for use by DocumentService.upload() to avoid
 *       async race condition.</li>
 *   <li>Spring AI 1.0: Document.getContent() not getText().</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IngestionService {

    private final VectorStore vectorStore;
    private final RetrievalService retrievalService;
    private final DocumentRepository documentRepository;
    private final AppProperties appProperties;

    @PostConstruct
    public void autoIngest() {
        if (!appProperties.getIngestion().isAutoIngest()) {
            log.info("Auto-ingest disabled");
            return;
        }
        String path = appProperties.getIngestion().getDocumentsPath();
        log.info("Auto-ingesting documents from: {}", path);
        try {
            int count = ingestDirectory(path);
            log.info("Auto-ingest complete: {} chunks indexed", count);
        } catch (Exception e) {
            log.warn("Auto-ingest failed (non-fatal): {}", e.getMessage());
        }
    }

    /**
     * Ingest all supported files from a directory.
     * Returns total chunk count.
     */
    public int ingestDirectory(String directoryPath) throws Exception {
        Path dir = Path.of(directoryPath);
        if (!Files.exists(dir)) {
            log.warn("Documents directory not found: {}", directoryPath);
            return 0;
        }

        List<Document> allChunks = new ArrayList<>();
        int fileCount = 0;

        File[] files = dir.toFile().listFiles();
        if (files == null) return 0;

        for (File file : files) {
            if (!file.isFile()) continue;
            String name = file.getName().toLowerCase();
            if (!name.endsWith(".txt") && !name.endsWith(".md") &&
                !name.endsWith(".pdf") && !name.endsWith(".docx")) continue;

            try {
                List<Document> chunks = ingestFileSynchronous(file.getAbsolutePath());
                allChunks.addAll(chunks);
                fileCount++;
            } catch (Exception e) {
                log.warn("Failed to ingest file {}: {}", file.getName(), e.getMessage());
            }
        }

        if (!allChunks.isEmpty()) {
            retrievalService.addDocuments(allChunks);
        }

        log.info("Ingested {} files → {} chunks", fileCount, allChunks.size());
        return allChunks.size();
    }

    /**
     * Async variant — used for background re-ingestion tasks.
     * Do NOT use from DocumentService.upload() (race condition).
     */
    @Async("ragTaskExecutor")
    public void ingestFileAsync(String filePath) {
        try {
            ingestFileSynchronous(filePath);
        } catch (Exception e) {
            log.error("Async ingestion failed for {}: {}", filePath, e.getMessage());
        }
    }

    /**
     * Synchronous ingestion — safe to call from any context.
     * Returns the list of chunks added to the vector store.
     *
     * <p>FIX: TokenTextSplitter(defaultChunkSize, minChunkSizeChars,
     * minChunkLengthToEmbed, maxNumChunks, keepSeparator) — Spring AI 1.0 API.
     */
    public List<Document> ingestFileSynchronous(String filePath) throws Exception {
        Path path = Path.of(filePath);
        String filename = path.getFileName().toString();

        log.debug("Ingesting file: {}", filename);

        // Load document
        TextReader reader = new TextReader(new FileSystemResource(path));
        List<Document> rawDocs = reader.get();

        // FIX: TokenTextSplitter correct constructor for Spring AI 1.0
        // (defaultChunkSize, minChunkSizeChars, minChunkLengthToEmbed, maxNumChunks, keepSeparator)
        AppProperties.Ingestion cfg = appProperties.getIngestion();
        TokenTextSplitter splitter = new TokenTextSplitter(
                cfg.getChunkSize(),   // defaultChunkSize
                50,                   // minChunkSizeChars
                5,                    // minChunkLengthToEmbed
                10000,                // maxNumChunks
                true                  // keepSeparator
        );
        List<Document> chunks = splitter.apply(rawDocs);

        // Enrich metadata
        for (int i = 0; i < chunks.size(); i++) {
            Document chunk = chunks.get(i);
            chunk.getMetadata().put("source", filename);
            chunk.getMetadata().put("chunkIndex", i);
        }

        // Store in vector store
        vectorStore.add(chunks);

        // Update BM25 index
        retrievalService.addDocuments(chunks);

        // Track metadata
        String docId = UUID.randomUUID().toString();
        documentRepository.save(DocumentEntity.builder()
                .id(docId)
                .filename(filename)
                .path(filePath)
                .contentType(detectContentType(filename))
                .sizeBytes(Files.size(path))
                .chunkCount(chunks.size())
                .status("INGESTED")
                .ingestedAt(Instant.now())
                .build());

        log.info("Ingested {} → {} chunks", filename, chunks.size());
        return chunks;
    }

    private String detectContentType(String filename) {
        if (filename.endsWith(".pdf"))  return "application/pdf";
        if (filename.endsWith(".docx")) return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
        if (filename.endsWith(".md"))   return "text/markdown";
        return "text/plain";
    }
}
