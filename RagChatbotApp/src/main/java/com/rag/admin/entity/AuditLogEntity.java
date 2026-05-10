package com.rag.admin.entity;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.Map;

@Data
@Builder
public class AuditLogEntity {

    private String id;
    private Instant timestamp;
    private String event;
    private String userId;
    private String role;
    private Map<String, Object> extras;
}
