package com.rag.mcp.dto;

import lombok.Builder;
import lombok.Data;

import java.util.Map;

/**
 * MCP tool definition — describes a tool the LLM can call.
 */
@Data
@Builder
public class McpToolDefinition {

    private String name;
    private String description;
    private Map<String, Object> parameters;   // JSON Schema style
}
