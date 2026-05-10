package com.rag.document.dto;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;

@Data
@Builder
public class DocumentResponse {

    private String  id;
    private String  filename;
    private String  contentType;
    private long    sizeBytes;
    private int     chunkCount;
    private String  status;
    private Instant ingestedAt;
}
