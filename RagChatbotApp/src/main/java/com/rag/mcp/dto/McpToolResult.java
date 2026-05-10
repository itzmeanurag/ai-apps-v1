package com.rag.mcp.dto;

import lombok.Builder;
import lombok.Data;

/**
 * Result of executing an MCP tool.
 */
@Data
@Builder
public class McpToolResult {

    private String toolName;
    private boolean success;
    private Object  data;
    private String  error;
}
