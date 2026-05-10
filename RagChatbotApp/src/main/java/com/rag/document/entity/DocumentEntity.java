package com.rag.document.entity;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;

/**
 * In-memory document metadata record.
 */
@Data
@Builder
public class DocumentEntity {

    private String id;
    private String filename;
    private String path;
    private String contentType;
    private long   sizeBytes;
    private int    chunkCount;
    private String status;   // PENDING, INGESTED, FAILED
    private Instant ingestedAt;
}
