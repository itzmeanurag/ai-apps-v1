package com.rag.mcp.service;

import com.rag.mcp.dto.McpToolCall;
import com.rag.mcp.dto.McpToolResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * Executes MCP tool calls by routing to McpDatabaseService.
 *
 * <p>FIX: all 6 tools now handled — previously missing "attendance" and
 * "team_stats" cases. Tool names updated to match McpToolRegistry spec:
 * employee_info, leave_requests, expenses, attendance, performance, team_stats.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class McpToolExecutor {

    private final McpDatabaseService dbService;

    public McpToolResult execute(McpToolCall toolCall) {
        String name = toolCall.getToolName();
        Map<String, Object> args = toolCall.getArguments() != null
                ? toolCall.getArguments() : Map.of();

        log.debug("Executing MCP tool: {} args={}", name, args);

        try {
            Object result = switch (name) {
                case "employee_info" -> {
                    Integer empId = intOrNull(args, "employee_id");
                    if (empId != null) {
                        yield dbService.getEmployeeById(empId);
                    } else {
                        yield dbService.getEmployees(str(args, "department"), str(args, "status"));
                    }
                }
                case "leave_requests" -> dbService.getLeaveRequests(
                        intOrNull(args, "employee_id"), str(args, "status"));

                case "expenses" -> dbService.getExpenseReports(
                        intOrNull(args, "employee_id"), str(args, "status"));

                case "attendance" -> dbService.getAttendance(
                        intVal(args, "employee_id"),
                        str(args, "from_date"),
                        str(args, "to_date"));

                case "performance" -> dbService.getPerformanceReviews(
                        intOrNull(args, "employee_id"), str(args, "review_period"));

                case "team_stats" -> dbService.getTeamStats(str(args, "department"));

                default -> throw new IllegalArgumentException("Unknown tool: " + name);
            };

            return McpToolResult.builder()
                    .toolName(name).success(true).data(result).build();

        } catch (Exception e) {
            log.warn("Tool execution failed: {} — {}", name, e.getMessage());
            return McpToolResult.builder()
                    .toolName(name).success(false).error(e.getMessage()).build();
        }
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private String str(Map<String, Object> args, String key) {
        Object val = args.get(key);
        return val != null ? val.toString() : null;
    }

    private int intVal(Map<String, Object> args, String key) {
        Object val = args.get(key);
        if (val == null) throw new IllegalArgumentException("Missing required argument: " + key);
        return Integer.parseInt(val.toString());
    }

    private Integer intOrNull(Map<String, Object> args, String key) {
        Object val = args.get(key);
        return val != null ? Integer.parseInt(val.toString()) : null;
    }
}
