package com.rag.document.dto;

import lombok.Data;

/**
 * Optional metadata that can accompany a document upload.
 */
@Data
public class DocumentUploadRequest {

    private String description;
    private String tags;
}
