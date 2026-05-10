package com.rag.mcp.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rag.mcp.dto.McpToolCall;
import com.rag.mcp.dto.McpToolDefinition;
import com.rag.mcp.dto.McpToolResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * ReAct pattern orchestrator: LLM → TOOL_CALL parse → execute → second LLM call.
 *
 * <p>Loop:
 * <ol>
 *   <li>Send query + tool definitions to LLM</li>
 *   <li>Parse TOOL_CALL from response</li>
 *   <li>Execute tool via McpToolExecutor</li>
 *   <li>Feed result back to LLM for final answer</li>
 *   <li>Repeat up to maxIterations</li>
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class McpChatOrchestrator {

    private final ChatClient chatClient;
    private final McpToolRegistry toolRegistry;
    private final McpToolExecutor toolExecutor;
    private final ObjectMapper objectMapper;

    private static final String REACT_SYSTEM_PROMPT = """
            You are an HR assistant with access to database tools.
            
            Available tools:
            {tools}
            
            To use a tool, respond with EXACTLY this format (nothing else on that line):
            TOOL_CALL: {"tool": "tool_name", "args": {"param": "value"}}
            
            After receiving tool results, provide a helpful natural language answer.
            If no tool is needed, answer directly.
            """;

    public String orchestrate(String query, int maxIterations) {
        List<McpToolDefinition> tools = toolRegistry.getAllTools();
        String toolsJson = buildToolsDescription(tools);

        String systemPrompt = REACT_SYSTEM_PROMPT.replace("{tools}", toolsJson);
        StringBuilder conversationHistory = new StringBuilder();
        conversationHistory.append("User query: ").append(query).append("\n\n");

        for (int iteration = 0; iteration < maxIterations; iteration++) {
            String prompt = conversationHistory.toString();

            String response = chatClient.prompt()
                    .system(systemPrompt)
                    .user(prompt)
                    .call()
                    .content();

            if (response == null) break;

            log.debug("ReAct iteration {}: {}", iteration + 1, response.substring(0, Math.min(100, response.length())));

            // Check for TOOL_CALL
            McpToolCall toolCall = parseToolCall(response);
            if (toolCall == null) {
                // No tool call — this is the final answer
                return response.strip();
            }

            // Execute tool
            McpToolResult result = toolExecutor.execute(toolCall);
            conversationHistory.append("Assistant: ").append(response).append("\n\n");
            conversationHistory.append("Tool result for ").append(toolCall.getToolName()).append(":\n");
            conversationHistory.append(formatResult(result)).append("\n\n");
            conversationHistory.append("Now provide a helpful answer based on the tool result:\n");
        }

        return "I was unable to complete the request within the allowed iterations.";
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private McpToolCall parseToolCall(String response) {
        int idx = response.indexOf("TOOL_CALL:");
        if (idx < 0) return null;

        try {
            String jsonPart = response.substring(idx + "TOOL_CALL:".length()).strip();
            int end = jsonPart.indexOf('\n');
            if (end > 0) jsonPart = jsonPart.substring(0, end).strip();

            Map<?, ?> parsed = objectMapper.readValue(jsonPart, Map.class);
            String toolName = (String) parsed.get("tool");
            @SuppressWarnings("unchecked")
            Map<String, Object> args = (Map<String, Object>) parsed.getOrDefault("args", Map.of());

            return McpToolCall.builder().toolName(toolName).arguments(args).build();
        } catch (Exception e) {
            log.debug("Failed to parse TOOL_CALL: {}", e.getMessage());
            return null;
        }
    }

    private String buildToolsDescription(List<McpToolDefinition> tools) {
        StringBuilder sb = new StringBuilder();
        for (McpToolDefinition tool : tools) {
            sb.append("- ").append(tool.getName()).append(": ").append(tool.getDescription()).append("\n");
        }
        return sb.toString();
    }

    private String formatResult(McpToolResult result) {
        if (!result.isSuccess()) return "Error: " + result.getError();
        try {
            return objectMapper.writeValueAsString(result.getData());
        } catch (Exception e) {
            return result.getData() != null ? result.getData().toString() : "null";
        }
    }
}
