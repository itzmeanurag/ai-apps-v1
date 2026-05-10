package com.rag.common.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Dot-access wrapper for all app.* properties in application.yml.
 * Mirrors the Python cfg object (cfg.models.generator, cfg.retrieval.top_k, etc.)
 */
@Data
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private Jwt jwt = new Jwt();
    private Retrieval retrieval = new Retrieval();
    private Ingestion ingestion = new Ingestion();
    private Guardrails guardrails = new Guardrails();
    private Memory memory = new Memory();
    private Audit audit = new Audit();
    private Mcp mcp = new Mcp();

    @Data
    public static class Jwt {
        private String secret = "change-me-in-production-must-be-32-chars-minimum";
        private int expirationMinutes = 60;
        private String algorithm = "HS256";
    }

    @Data
    public static class Retrieval {
        private int topK = 5;
        private int rerankTopK = 3;
        private double bm25Weight = 0.4;
        private double vectorWeight = 0.6;
        private int rrfK = 60;
        private double similarityThreshold = 0.3;
    }

    @Data
    public static class Ingestion {
        private String documentsPath = "./data/documents";
        private int chunkSize = 512;
        private int chunkOverlap = 64;
        private boolean autoIngest = true;
    }

    @Data
    public static class Guardrails {
        private boolean enableContentSafety = true;
        private boolean enablePiiDetection = true;
        private boolean enablePiiAnonymization = true;
        private boolean enableOutputScanning = true;
        private int maxInputLength = 2000;
    }

    @Data
    public static class Memory {
        private int bufferSize = 6;
        private int summaryThreshold = 4;
        private int maxKeyFacts = 20;
        private String sessionDir = "./data/sessions";
        private int sessionAgeDays = 30;
    }

    @Data
    public static class Audit {
        private String logFile = "./data/audit.jsonl";
    }

    @Data
    public static class Mcp {
        private boolean enabled = true;
        private int reactMaxIterations = 5;
    }
}
