# Architecture — RAG Chatbot App

---

## System Diagram

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                              CLIENT LAYER                                   │
│                                                                             │
│   Browser (Thymeleaf UI)    REST Client    Python MCP Client                │
│   http://localhost:8080     curl / Postman  requests.post("/mcp/chat")      │
└──────────────────────────────────┬──────────────────────────────────────────┘
                                   │ HTTPS
┌──────────────────────────────────▼──────────────────────────────────────────┐
│                         SPRING BOOT APPLICATION                             │
│                                                                             │
│  ┌─────────────────────────────────────────────────────────────────────┐   │
│  │                        FILTER CHAIN                                  │   │
│  │  RequestCorrelation → SecurityHeaders → RateLimit → JwtAuth         │   │
│  └──────────────────────────────┬──────────────────────────────────────┘   │
│                                 │                                           │
│  ┌──────────┐  ┌─────────────┐  │  ┌──────────────┐  ┌──────────────────┐  │
│  │  auth/   │  │   chat/     │  │  │  document/   │  │     admin/       │  │
│  │          │  │             │  │  │              │  │                  │  │
│  │AuthCtrl  │  │ChatCtrl     │  │  │DocumentCtrl  │  │AdminCtrl         │  │
│  │AuthSvc   │  │StreamCtrl   │  │  │DocumentSvc   │  │AuditService      │  │
│  │JwtSvc    │  │ChatService  │  │  │IngestionSvc  │  │MetricsService    │  │
│  │UserRepo  │  │MemoryService│  │  │DocumentRepo  │  │FeedbackService   │  │
│  └──────────┘  └──────┬──────┘  │  └──────────────┘  └──────────────────┘  │
│                       │         │                                           │
│  ┌──────────┐  ┌──────▼──────┐  │  ┌──────────────┐  ┌──────────────────┐  │
│  │guardrail/│  │  search/    │  │  │    mcp/      │  │    common/       │  │
│  │          │  │             │  │  │              │  │                  │  │
│  │GuardSvc  │◄─┤RetrievalSvc │  │  │McpServerCtrl │  │AppConfig         │  │
│  │          │  │EvaluationSvc│  │  │McpOrchestrator  │SecurityConfig    │  │
│  └──────────┘  └──────┬──────┘  │  │McpToolExecutor  │GracefulShutdown  │  │
│                       │         │  │McpDatabaseSvc│  │ScheduledTasks    │  │
│                       │         │  └──────┬───────┘  │StartupValidator  │  │
│                       │         │         │           └──────────────────┘  │
└───────────────────────┼─────────┼─────────┼───────────────────────────────┘
                        │         │         │
        ┌───────────────┼─────────┼─────────┼──────────────────────────────┐
        │               │  EXTERNAL SERVICES│                              │
        │               │         │         │                              │
        │  ┌────────────▼──┐  ┌───▼──────┐  ┌──────────────────────────┐  │
        │  │  ChromaDB     │  │  Ollama  │  │  H2 / PostgreSQL         │  │
        │  │  Vector Store │  │  LLM API │  │  HR Tables (6)           │  │
        │  │  :8000        │  │  :11434  │  │  :5432 (prod)            │  │
        │  └───────────────┘  └──────────┘  └──────────────────────────┘  │
        │                                                                   │
        │  ┌──────────────┐  ┌──────────────┐                              │
        │  │  Prometheus  │  │   Grafana    │                              │
        │  │  :9090       │  │   :3000      │                              │
        │  └──────────────┘  └──────────────┘                              │
        └───────────────────────────────────────────────────────────────────┘
```

---

## Component Table by Module

### `common/` — Foundation

| Component | Type | Responsibility |
|---|---|---|
| `AppProperties` | `@ConfigurationProperties` | Dot-access wrapper for all `app.*` YAML config |
| `AppConfig` | `@Configuration` | ObjectMapper, Caffeine CacheManager, ThreadPoolTaskExecutor |
| `AiConfig` | `@Configuration` | Spring AI `ChatClient` bean with default system prompt |
| `SecurityConfig` | `@Configuration` | JWT filter chain, CORS, RBAC rules (ordered correctly) |
| `WebConfig` | `@Configuration` | Registers `RequestLoggingInterceptor` for `/api/**` |
| `GracefulShutdownConfig` | `@Configuration` | 30-second Tomcat connector drain on `ContextClosedEvent` |
| `RequestCorrelationFilter` | `OncePerRequestFilter` | Assigns UUID correlation ID, puts in MDC + response header |
| `SecurityHeadersFilter` | `OncePerRequestFilter` | CSP, X-Frame-Options, X-XSS-Protection, Referrer-Policy |
| `RateLimitFilter` | `OncePerRequestFilter` | Sliding window 120 req/min per IP, returns 429 |
| `RequestLoggingInterceptor` | `HandlerInterceptor` | Logs method/URI/status/latency after each request |
| `GlobalExceptionHandler` | `@RestControllerAdvice` | Maps all exceptions to `ErrorResponse` envelope |
| `StartupValidator` | `@EventListener` | Warns on default JWT secret at `ApplicationReadyEvent` |
| `ScheduledTasks` | `@Scheduled` | Daily session cleanup (02:00) + 5-min health log |

### `auth/` — Authentication

| Component | Type | Responsibility |
|---|---|---|
| `AuthController` | `@RestController` | `POST /api/auth/login` → `LoginResponse` |
| `AuthService` | `@Service` | Validates credentials, calls `JwtService.generateToken()` |
| `JwtService` | `@Service` | JJWT 0.12 — generate/validate/extract claims from HS256 tokens |
| `UserDetailsServiceImpl` | `UserDetailsService` | Spring Security bridge → loads `UserEntity` from `UserRepository` |
| `JwtAuthenticationFilter` | `OncePerRequestFilter` | Extracts Bearer token, validates, sets `SecurityContext` |
| `UserRepository` | `@Repository` | `ConcurrentHashMap` in-memory store, seeded with 3 default users |
| `UserEntity` | POJO | Implements `UserDetails`, holds role as `ROLE_*` string |

### `chat/` — RAG Pipeline

| Component | Type | Responsibility |
|---|---|---|
| `ChatController` | `@RestController` | `POST /api/chat/ask`, session CRUD endpoints |
| `StreamController` | `@RestController` | `POST /api/chat/stream` → `Flux<String>` SSE |
| `ChatService` | `@Service` | Full 9-step RAG pipeline, `@CircuitBreaker`, `@Retry` |
| `MemoryService` | `@Service` | 3-layer memory: buffer (6) → summary (LLM) → facts (LLM) |
| `SessionRepository` | `@Repository` | File-based JSON sessions with per-session `ReentrantLock` |
| `SessionEntity` | POJO | Session state: buffer list, summary string, keyFacts list |

### `document/` — Ingestion

| Component | Type | Responsibility |
|---|---|---|
| `DocumentController` | `@RestController` | Upload/list/delete/reingest endpoints (ADMIN only) |
| `DocumentService` | `@Service` | Orchestrates upload with path sanitization |
| `IngestionService` | `@Service` | `@PostConstruct` auto-ingest, `TokenTextSplitter`, `VectorStore.add()` |
| `DocumentRepository` | `@Repository` | `ConcurrentHashMap` in-memory document metadata |

### `search/` — Retrieval

| Component | Type | Responsibility |
|---|---|---|
| `SearchController` | `@RestController` | `POST /api/search` — retrieval without generation |
| `RetrievalService` | `@Service` | BM25 index + ChromaDB vector search + RRF fusion |
| `EvaluationService` | `@Service` | LLM-as-judge: relevance + groundedness scoring (0–1) |

### `guardrail/` — Safety

| Component | Type | Responsibility |
|---|---|---|
| `GuardrailService` | `@Service` | Input sanitize, 6-category regex check, PII detect/anonymize/block |

### `mcp/` — Model Context Protocol

| Component | Type | Responsibility |
|---|---|---|
| `McpServerController` | `@RestController` | `/mcp/tools`, `/mcp/tools/execute`, `/mcp/chat`, `/mcp/health` |
| `McpToolRegistry` | `@Service` | Defines 6 tool schemas (employee_info, leave_requests, expenses, attendance, performance, team_stats) |
| `McpToolExecutor` | `@Service` | Routes tool calls to `McpDatabaseService` via switch expression |
| `McpDatabaseService` | `@Service` | `NamedParameterJdbcTemplate` queries against 6 HR tables |
| `McpChatOrchestrator` | `@Service` | ReAct loop: inject tools → parse TOOL_CALL → execute → re-generate |

### `admin/` — Operations

| Component | Type | Responsibility |
|---|---|---|
| `AdminController` | `@RestController` | Metrics, audit, dashboard, feedback endpoints |
| `AuditService` | `@Service` | `@Async` JSONL writer with `ReentrantLock`, no self-invocation |
| `MetricsService` | `@Service` | `AtomicInteger` counters + Micrometer `Counter` and `Timer` |
| `FeedbackService` | `@Service` | `@Async` JSONL feedback writer for future fine-tuning |

---

## Request Flow with MCP Tool Calling

```
POST /mcp/chat  {"query": "How many pending leave requests are there?"}
  │
  ├─ McpServerController.chat()
  │
  └─ McpChatOrchestrator.orchestrate(query, maxIterations=5)
       │
       ├─ ITERATION 1
       │    Build prompt:
       │      "Available tools: employee_info, leave_requests, expenses..."
       │      "User query: How many pending leave requests are there?"
       │
       │    ChatClient.prompt().system(REACT_SYSTEM_PROMPT).user(prompt).call()
       │
       │    LLM responds:
       │      TOOL_CALL: {"tool": "leave_requests", "args": {"status": "PENDING"}}
       │
       │    parseToolCall() → McpToolCall{toolName="leave_requests", args={status=PENDING}}
       │
       │    McpToolExecutor.execute(toolCall)
       │      → McpDatabaseService.getLeaveRequests(null, "PENDING")
       │      → SQL: SELECT lr.*, e.first_name, e.last_name FROM leave_requests lr
       │              JOIN employees e ON lr.employee_id = e.id
       │              WHERE lr.status = 'PENDING' ORDER BY lr.created_at DESC
       │      → Returns: [{id:3, employee_id:3, leave_type:PTO, ...}, ...]
       │
       ├─ ITERATION 2
       │    Append tool result to conversation history
       │    "Tool result for leave_requests: [{...}]"
       │    "Now provide a helpful answer based on the tool result:"
       │
       │    ChatClient.prompt()...call()
       │
       │    LLM responds (no TOOL_CALL):
       │      "There are currently 2 pending leave requests: Carol Williams
       │       (PTO, Aug 1–5) and Emma Brown (PTO, Sep 10–12)."
       │
       └─ Return final answer (no TOOL_CALL detected → exit loop)
```

---

## Thread Safety Table

| Component | Mechanism | Notes |
|---|---|---|
| `UserRepository` | `ConcurrentHashMap` | All reads/writes atomic |
| `DocumentRepository` | `ConcurrentHashMap` | All reads/writes atomic |
| `RetrievalService` BM25 index | `synchronized` methods + `CopyOnWriteArrayList` | Index rebuild is synchronized; reads are lock-free |
| `SessionRepository` | Per-session `ReentrantLock` | Different sessions never block each other |
| `AuditService` JSONL writer | `ReentrantLock` | Single writer lock across all threads |
| `FeedbackService` JSONL writer | `ReentrantLock` | Same pattern as AuditService |
| `RateLimitFilter` IP windows | `ConcurrentHashMap.compute()` | Atomic update per IP |
| `MetricsService` counters | `AtomicInteger` / `AtomicLong` | Lock-free increment |
| `MemoryService` session state | File-based + per-session lock in `SessionRepository` | Concurrent sessions safe |
| `GracefulShutdownConfig` | `ThreadPoolExecutor.awaitTermination()` | 30s drain before force-shutdown |

---

## Production Swap Guide

The app is designed so switching from local to cloud requires changing 2–3 lines.

### LLM: Ollama → OpenAI

```yaml
# application-prod.yml
spring:
  ai:
    openai:
      api-key: ${OPENAI_API_KEY}
      chat:
        model: gpt-4o
```

```xml
<!-- pom.xml: replace spring-ai-starter-model-ollama with -->
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-starter-model-openai</artifactId>
</dependency>
```

### Vector Store: ChromaDB → PGVector

```yaml
spring:
  ai:
    vectorstore:
      pgvector:
        index-type: HNSW
        distance-type: COSINE_DISTANCE
        dimensions: 768
```

```xml
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-starter-vector-store-pgvector</artifactId>
</dependency>
```

### Vector Store: ChromaDB → Redis

```yaml
spring:
  ai:
    vectorstore:
      redis:
        uri: redis://localhost:6379
        index: rag-index
        prefix: rag:
```

### User Store: In-memory → Database

Replace `UserRepository` (ConcurrentHashMap) with a JPA `@Repository` backed by the `users` table. `UserDetailsServiceImpl` requires no changes — it only calls `findByUsername()`.

### Session Store: File-based → Redis

Replace `SessionRepository` file I/O with `RedisTemplate<String, SessionEntity>`. The `MemoryService` interface requires no changes.
