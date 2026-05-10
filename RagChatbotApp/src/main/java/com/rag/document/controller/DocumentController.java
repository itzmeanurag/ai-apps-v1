package com.rag.document.controller;

import com.rag.document.dto.DocumentResponse;
import com.rag.document.service.DocumentService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

/**
 * Document management endpoints — ADMIN only.
 *
 * <ul>
 *   <li>POST   /api/documents/upload  — upload and ingest a file</li>
 *   <li>GET    /api/documents         — list all ingested documents</li>
 *   <li>DELETE /api/documents/{id}    — delete a document</li>
 *   <li>POST   /api/documents/reingest — re-ingest from directory</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/documents")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class DocumentController {

    private final DocumentService documentService;

    @PostMapping("/upload")
    public ResponseEntity<DocumentResponse> upload(@RequestParam("file") MultipartFile file) throws Exception {
        return ResponseEntity.ok(documentService.upload(file));
    }

    @GetMapping
    public ResponseEntity<List<DocumentResponse>> list() {
        return ResponseEntity.ok(documentService.listAll());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, String>> delete(@PathVariable String id) {
        documentService.delete(id);
        return ResponseEntity.ok(Map.of("status", "deleted", "id", id));
    }

    @PostMapping("/reingest")
    public ResponseEntity<Map<String, Object>> reingest(
            @RequestParam(defaultValue = "./data/documents") String directory) throws Exception {
        int count = documentService.reingest(directory);
        return ResponseEntity.ok(Map.of("status", "ok", "chunksIndexed", count, "directory", directory));
    }
}
