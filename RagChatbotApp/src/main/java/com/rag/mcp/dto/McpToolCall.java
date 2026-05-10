package com.rag.mcp.dto;

import lombok.Builder;
import lombok.Data;

import java.util.Map;

/**
 * A tool call parsed from LLM output in the ReAct loop.
 */
@Data
@Builder
public class McpToolCall {

    private String toolName;
    private Map<String, Object> arguments;
}
