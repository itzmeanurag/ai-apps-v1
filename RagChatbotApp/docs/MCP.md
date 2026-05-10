# MCP — Model Context Protocol

---

## What Is MCP?

MCP (Model Context Protocol) is a standard that lets an LLM call external tools during a conversation. Instead of the LLM guessing from training data, it can request live data from a database, API, or any service — then use that data to generate a grounded answer.

This app implements an MCP **server** with 6 HR database tools. Any MCP-compatible client (Python, JavaScript, curl) can call it.

---

## The 6 HR Database Tools

| Tool Name | Description | Required Args | Optional Args |
|---|---|---|---|
| `employee_info` | Get employee list or single employee details | — | `employee_id`, `department`, `status` |
| `leave_requests` | List leave requests | — | `employee_id`, `status` (PENDING/APPROVED/REJECTED) |
| `expenses` | List expense reports | — | `employee_id`, `status` (PENDING/APPROVED) |
| `attendance` | Get attendance records for a date range | `employee_id`, `from_date`, `to_date` | — |
| `performance` | List performance reviews | — | `employee_id`, `review_period` (e.g. 2025-ANNUAL) |
| `team_stats` | Aggregated HR stats (headcount, open positions, pending items) | — | `department` |

All tools use `NamedParameterJdbcTemplate` with named parameters — no string concatenation, no SQL injection risk.

---

## How DB Tools Work — End-to-End

```
POST /mcp/tools/execute
Body: {"toolName": "leave_requests", "arguments": {"status": "PENDING"}}
  │
  ├─ McpServerController.executeTool()
  │    Validates tool exists via McpToolRegistry.toolExists()
  │
  ├─ McpToolExecutor.execute(toolCall)
  │    switch(toolName) {
  │      case "leave_requests" → dbService.getLeaveRequests(null, "PENDING")
  │    }
  │
  ├─ McpDatabaseService.getLeaveRequests(employeeId=null, status="PENDING")
  │    SQL:
  │      SELECT lr.*, e.first_name, e.last_name
  │      FROM leave_requests lr
  │      JOIN employees e ON lr.employee_id = e.id
  │      WHERE lr.status = :status
  │      ORDER BY lr.created_at DESC
  │
  │    NamedParameterJdbcTemplate.queryForList(sql, params)
  │    → H2 (dev) or PostgreSQL (prod)
  │
  └─ Returns: McpToolResult { toolName, success=true, data=[{...}, {...}] }
```

---

## ReAct Pattern — McpChatOrchestrator

ReAct (Reason + Act) is a prompting pattern where the LLM alternates between reasoning and calling tools.

```
POST /mcp/chat
Body: {"query": "Which employees have pending leave requests?", "maxIterations": 5}

ITERATION 1:
  System prompt includes tool definitions:
    "- leave_requests: List leave requests. Filter by employee_id and/or status."
    "- employee_info: Get employee information..."
    ...

  User prompt: "Which employees have pending leave requests?"

  LLM output:
    TOOL_CALL: {"tool": "leave_requests", "args": {"status": "PENDING"}}

  parseToolCall() detects "TOOL_CALL:" prefix → extracts JSON
  McpToolExecutor.execute() → McpDatabaseService.getLeaveRequests(null, "PENDING")
  Result: [{employee: "Carol Williams", leave_type: "PTO", start: "2026-08-01"}, ...]

ITERATION 2:
  Conversation history now includes tool result
  Prompt: "Tool result for leave_requests: [{...}]\nNow provide a helpful answer:"

  LLM output (no TOOL_CALL):
    "There are 2 employees with pending leave requests:
     1. Carol Williams — PTO from Aug 1–5, 2026
     2. Emma Brown — PTO from Sep 10–12, 2026"

  No TOOL_CALL detected → return final answer
```

---

## Security Model

The MCP endpoints are **intentionally public** (`/mcp/**` is `permitAll()` in SecurityConfig). This is by design — MCP is a machine-to-machine protocol meant to be called by other services, agents, and clients.

**What protects the data:**
- All SQL uses named parameters — no injection possible
- Queries are read-only SELECT statements only
- No write operations exposed via MCP
- Rate limiting still applies (120 req/min per IP via `RateLimitFilter`)
- In production: restrict `/mcp/**` to internal network via nginx/ALB

**To add authentication to MCP** (optional):
```java
// In SecurityConfig, change:
.requestMatchers("/mcp/**").permitAll()
// To:
.requestMatchers("/mcp/**").hasRole("ADMIN")
```

---

## Python Client Usage

```python
import requests

BASE = "http://localhost:8080"

# 1. List available tools
tools = requests.get(f"{BASE}/mcp/tools").json()
for tool in tools:
    print(f"{tool['name']}: {tool['description']}")

# 2. Execute a tool directly
result = requests.post(f"{BASE}/mcp/tools/execute", json={
    "toolName": "employee_info",
    "arguments": {"department": "Engineering", "status": "ACTIVE"}
}).json()
print(result["data"])

# 3. Natural language query (ReAct orchestration)
response = requests.post(f"{BASE}/mcp/chat", json={
    "query": "Show me all pending expense reports over $500",
    "maxIterations": 5
}).json()
print(response["answer"])

# 4. Get team stats
stats = requests.post(f"{BASE}/mcp/tools/execute", json={
    "toolName": "team_stats",
    "arguments": {"department": "Engineering"}
}).json()
print(stats["data"])

# 5. Attendance for an employee
attendance = requests.post(f"{BASE}/mcp/tools/execute", json={
    "toolName": "attendance",
    "arguments": {
        "employee_id": 1,
        "from_date": "2026-05-01",
        "to_date": "2026-05-31"
    }
}).json()
print(attendance["data"])
```

---

## Full End-to-End Flow Diagram

```
Python Client / curl / Agent
        │
        │  POST /mcp/chat
        │  {"query": "Who has the highest performance rating?"}
        │
        ▼
McpServerController.chat()
        │
        ▼
McpChatOrchestrator.orchestrate(query, maxIterations=5)
        │
        ├─ Build REACT_SYSTEM_PROMPT
        │    Includes all 6 tool descriptions
        │
        ├─ LOOP (up to 5 iterations)
        │    │
        │    ├─ ChatClient → Ollama → Mistral 7B
        │    │    Input:  system prompt + conversation history
        │    │    Output: either TOOL_CALL or final answer
        │    │
        │    ├─ IF "TOOL_CALL:" detected in output:
        │    │    │
        │    │    ├─ parseToolCall() → McpToolCall{tool, args}
        │    │    │
        │    │    ├─ McpToolExecutor.execute()
        │    │    │    switch(toolName):
        │    │    │      "performance" → McpDatabaseService.getPerformanceReviews()
        │    │    │        SQL: SELECT pr.*, e.first_name, e.last_name
        │    │    │             FROM performance_reviews pr
        │    │    │             JOIN employees e ON pr.employee_id = e.id
        │    │    │             ORDER BY pr.review_date DESC
        │    │    │        → H2 / PostgreSQL
        │    │    │        → [{employee: "Alice Johnson", rating: 5, ...}]
        │    │    │
        │    │    └─ Append result to conversation history
        │    │         "Tool result for performance: [{...}]"
        │    │         "Now provide a helpful answer:"
        │    │
        │    └─ IF no "TOOL_CALL:" → final answer → EXIT LOOP
        │
        └─ Return {"answer": "Alice Johnson has the highest rating of 5..."}
                │
                ▼
        Python Client receives JSON response
```

---

## Adding a New MCP Tool

### 1. Add the SQL method to `McpDatabaseService`

```java
public List<Map<String, Object>> getTrainingRecords(Integer employeeId) {
    String sql = "SELECT * FROM training_records " +
                 (employeeId != null ? "WHERE employee_id = :employeeId " : "") +
                 "ORDER BY completion_date DESC";
    MapSqlParameterSource params = new MapSqlParameterSource();
    if (employeeId != null) params.addValue("employeeId", employeeId);
    return namedJdbc.queryForList(sql, params);
}
```

### 2. Register the tool in `McpToolRegistry`

```java
McpToolDefinition.builder()
    .name("training_records")
    .description("List employee training and certification records.")
    .parameters(Map.of(
        "type", "object",
        "properties", Map.of(
            "employee_id", Map.of("type", "integer", "description", "Employee ID (optional)")
        )
    ))
    .build()
```

### 3. Add the case to `McpToolExecutor`

```java
case "training_records" -> dbService.getTrainingRecords(intOrNull(args, "employee_id"));
```

### 4. Add the table to `schema.sql` and sample data to `data.sql`

That's it — no controller changes needed.
