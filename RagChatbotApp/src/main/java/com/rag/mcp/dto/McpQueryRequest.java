package com.rag.mcp.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * Natural language query sent to the MCP ReAct orchestrator.
 */
@Data
public class McpQueryRequest {

    @NotBlank(message = "Query is required")
    private String query;

    private int maxIterations = 5;
}
