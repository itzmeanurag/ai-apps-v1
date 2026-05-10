package com.rag.mcp.service;

import com.rag.mcp.dto.McpToolDefinition;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * Registry of 6 MCP HR database tools.
 *
 * <p>Tool names match the spec:
 * leave_requests, employee_info, expenses, team_stats, attendance, performance
 */
@Service
public class McpToolRegistry {

    public List<McpToolDefinition> getAllTools() {
        return List.of(

            McpToolDefinition.builder()
                .name("employee_info")
                .description("Get employee information. Filter by department and/or status. " +
                             "Pass employee_id to get a single employee's full details.")
                .parameters(Map.of(
                    "type", "object",
                    "properties", Map.of(
                        "employee_id", Map.of("type", "integer",
                                "description", "Numeric employee ID for single lookup (optional)"),
                        "department",  Map.of("type", "string",
                                "description", "Department name filter (optional)"),
                        "status",      Map.of("type", "string",
                                "description", "ACTIVE or INACTIVE (optional)")
                    )
                ))
                .build(),

            McpToolDefinition.builder()
                .name("leave_requests")
                .description("List leave requests. Filter by employee_id and/or status " +
                             "(PENDING, APPROVED, REJECTED).")
                .parameters(Map.of(
                    "type", "object",
                    "properties", Map.of(
                        "employee_id", Map.of("type", "integer",
                                "description", "Employee ID filter (optional)"),
                        "status",      Map.of("type", "string",
                                "description", "PENDING, APPROVED, or REJECTED (optional)")
                    )
                ))
                .build(),

            McpToolDefinition.builder()
                .name("expenses")
                .description("List expense reports. Filter by employee_id and/or status " +
                             "(PENDING, APPROVED).")
                .parameters(Map.of(
                    "type", "object",
                    "properties", Map.of(
                        "employee_id", Map.of("type", "integer",
                                "description", "Employee ID filter (optional)"),
                        "status",      Map.of("type", "string",
                                "description", "PENDING or APPROVED (optional)")
                    )
                ))
                .build(),

            McpToolDefinition.builder()
                .name("attendance")
                .description("Get attendance records for an employee within a date range.")
                .parameters(Map.of(
                    "type", "object",
                    "required", List.of("employee_id", "from_date", "to_date"),
                    "properties", Map.of(
                        "employee_id", Map.of("type", "integer",
                                "description", "Employee numeric ID"),
                        "from_date",   Map.of("type", "string",
                                "description", "Start date in YYYY-MM-DD format"),
                        "to_date",     Map.of("type", "string",
                                "description", "End date in YYYY-MM-DD format")
                    )
                ))
                .build(),

            McpToolDefinition.builder()
                .name("performance")
                .description("List performance reviews. Filter by employee_id and/or review_period " +
                             "(e.g. 2025-ANNUAL, 2026-H1).")
                .parameters(Map.of(
                    "type", "object",
                    "properties", Map.of(
                        "employee_id",   Map.of("type", "integer",
                                "description", "Employee ID filter (optional)"),
                        "review_period", Map.of("type", "string",
                                "description", "Review period e.g. 2025-ANNUAL (optional)")
                    )
                ))
                .build(),

            McpToolDefinition.builder()
                .name("team_stats")
                .description("Get aggregated team statistics: headcount by department, " +
                             "open positions, pending leave requests, and pending expenses.")
                .parameters(Map.of(
                    "type", "object",
                    "properties", Map.of(
                        "department", Map.of("type", "string",
                                "description", "Limit stats to a specific department (optional)")
                    )
                ))
                .build()
        );
    }

    public boolean toolExists(String name) {
        return getAllTools().stream().anyMatch(t -> t.getName().equals(name));
    }
}
