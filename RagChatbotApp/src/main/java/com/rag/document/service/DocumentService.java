package com.rag.document.service;

import com.rag.document.dto.DocumentResponse;
import com.rag.document.entity.DocumentEntity;
import com.rag.document.repository.DocumentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Document management service — upload, list, delete, re-ingest.
 *
 * <p>FIX: upload() calls ingestFileSynchronous() (not the @Async variant)
 * so the repository entry exists before we query it.
 * Path traversal protection: filename is sanitized before use.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentService {

    private final DocumentRepository documentRepository;
    private final IngestionService ingestionService;

    private static final String UPLOAD_DIR = "./data/uploads";

    public DocumentResponse upload(MultipartFile file) throws Exception {
        // FIX: sanitize filename to prevent path traversal
        String originalName = file.getOriginalFilename();
        if (originalName == null || originalName.isBlank()) {
            throw new IllegalArgumentException("Filename must not be blank");
        }
        String safeName = Path.of(originalName).getFileName().toString();

        Path uploadPath = Path.of(UPLOAD_DIR);
        Files.createDirectories(uploadPath);

        Path dest = uploadPath.resolve(safeName);
        file.transferTo(dest);

        // FIX: call synchronous ingest so the DocumentEntity is persisted
        // before we query the repository below
        ingestionService.ingestFileSynchronous(dest.toString());

        return documentRepository.findAll().stream()
                .filter(d -> d.getFilename().equals(safeName))
                .findFirst()
                .map(this::toResponse)
                .orElseThrow(() -> new RuntimeException("Document not found after ingestion: " + safeName));
    }

    public List<DocumentResponse> listAll() {
        return documentRepository.findAll().stream()
                .map(this::toResponse)
                .toList();
    }

    public void delete(String id) {
        documentRepository.findById(id).ifPresent(doc -> {
            try {
                Files.deleteIfExists(Path.of(doc.getPath()));
            } catch (IOException e) {
                log.warn("Could not delete file {}: {}", doc.getPath(), e.getMessage());
            }
            documentRepository.deleteById(id);
        });
    }

    public int reingest(String directoryPath) throws Exception {
        return ingestionService.ingestDirectory(directoryPath);
    }

    private DocumentResponse toResponse(DocumentEntity e) {
        return DocumentResponse.builder()
                .id(e.getId())
                .filename(e.getFilename())
                .contentType(e.getContentType())
                .sizeBytes(e.getSizeBytes())
                .chunkCount(e.getChunkCount())
                .status(e.getStatus())
                .ingestedAt(e.getIngestedAt())
                .build();
    }
}
