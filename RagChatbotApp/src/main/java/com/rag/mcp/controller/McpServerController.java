package com.rag.mcp.controller;

import com.rag.mcp.dto.*;
import com.rag.mcp.service.McpChatOrchestrator;
import com.rag.mcp.service.McpToolExecutor;
import com.rag.mcp.service.McpToolRegistry;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * MCP Server endpoints — no auth required (public tool discovery).
 *
 * <ul>
 *   <li>GET  /mcp/tools              — list all available tools</li>
 *   <li>POST /mcp/tools/execute      — execute a specific tool</li>
 *   <li>GET  /mcp/health             — MCP server health</li>
 *   <li>POST /mcp/chat               — ReAct orchestrated chat</li>
 * </ul>
 */
@RestController
@RequestMapping("/mcp")
@RequiredArgsConstructor
public class McpServerController {

    private final McpToolRegistry toolRegistry;
    private final McpToolExecutor toolExecutor;
    private final McpChatOrchestrator chatOrchestrator;

    @GetMapping("/tools")
    public ResponseEntity<List<McpToolDefinition>> listTools() {
        return ResponseEntity.ok(toolRegistry.getAllTools());
    }

    @PostMapping("/tools/execute")
    public ResponseEntity<McpToolResult> executeTool(@RequestBody McpToolCall toolCall) {
        if (!toolRegistry.toolExists(toolCall.getToolName())) {
            return ResponseEntity.badRequest().body(
                    McpToolResult.builder()
                            .toolName(toolCall.getToolName())
                            .success(false)
                            .error("Unknown tool: " + toolCall.getToolName())
                            .build());
        }
        return ResponseEntity.ok(toolExecutor.execute(toolCall));
    }

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health() {
        return ResponseEntity.ok(Map.of(
                "status",     "UP",
                "toolCount",  toolRegistry.getAllTools().size(),
                "protocol",   "MCP/1.0"
        ));
    }

    @PostMapping("/chat")
    public ResponseEntity<Map<String, String>> chat(@Valid @RequestBody McpQueryRequest request) {
        String answer = chatOrchestrator.orchestrate(
                request.getQuery(),
                request.getMaxIterations());
        return ResponseEntity.ok(Map.of("answer", answer));
    }
}
