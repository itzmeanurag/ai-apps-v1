# RAG Chatbot App — Java Edition

> Production-grade Retrieval-Augmented Generation chatbot built with Java 21, Spring Boot 3.5, and Spring AI 1.0.

---

## Tech Stack

| Layer | Technology | Version | Purpose |
|---|---|---|---|
| Language | Java | 21 | Virtual threads, records, sealed classes |
| Framework | Spring Boot | 3.5.0 | Auto-configuration, embedded Tomcat |
| AI Orchestration | Spring AI | 1.0.0 | ChatClient, VectorStore, advisors |
| LLM | Mistral 7B via Ollama | latest | Local inference, no API cost |
| Embeddings | nomic-embed-text via Ollama | latest | 768-dim semantic vectors |
| Vector Store | ChromaDB | latest | Persistent document embeddings |
| Retrieval | BM25 + Vector + RRF | custom | Hybrid search, +25–35% accuracy |
| Security | Spring Security + JJWT | 6.x / 0.12.6 | JWT stateless, RBAC |
| Resilience | Resilience4j | 2.2.0 | Circuit breaker, retry, rate limiter |
| Cache | Caffeine | Spring managed | In-memory response cache |
| Observability | Micrometer + Prometheus | Spring managed | Metrics, tracing |
| Tracing | OpenTelemetry | Spring managed | Distributed trace export |
| Database (dev) | H2 | runtime | In-memory, schema.sql + data.sql |
| Database (prod) | PostgreSQL + HikariCP | 16 | Connection pooling |
| UI | Thymeleaf | Spring managed | Server-side chat interface |
| Logging | Logback (structured JSON) | Spring managed | MDC correlation IDs |
| Security scan | OWASP Dependency-Check | 10.0.4 | CVE scanning at build time |
| Build | Maven | 3.9+ | Dependency management, BOM |
| Container | Docker (multi-stage) | — | Non-root, layered JAR |

---

## Quick Start

### Option A — Local (no Docker)

```bash
# 1. Prerequisites
java -version          # must be 21+
mvn -version           # must be 3.9+
ollama --version       # https://ollama.ai

# 2. Pull AI models (one-time, ~4.3 GB total)
ollama pull mistral
ollama pull nomic-embed-text

# 3. Start ChromaDB
docker run -d -p 8000:8000 --name chromadb chromadb/chroma

# 4. Clone and configure
cp .env.example .env
# Edit .env — set JWT_SECRET_KEY to a random 32+ char string

# 5. Run in dev profile (H2 in-memory, auto-ingest sample docs)
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev

# 6. Open the chat UI
open http://localhost:8080
# Login: employee1 / emp123
```

### Option B — Docker Compose (dev stack)

```bash
# Starts: app (H2 inside) + ChromaDB + Ollama
docker-compose -f docker-compose-dev.yml up -d

# Pull models into the Ollama container
docker exec rag-ollama-dev ollama pull mistral
docker exec rag-ollama-dev ollama pull nomic-embed-text

open http://localhost:8080
```

### Option C — Docker Compose (full prod stack)

```bash
# Starts: app + PostgreSQL + ChromaDB + Ollama + Prometheus + Grafana
cp .env.example .env
# Set JWT_SECRET_KEY and DATABASE_PASSWORD in .env

docker-compose up -d

docker exec rag-ollama ollama pull mistral
docker exec rag-ollama ollama pull nomic-embed-text

open http://localhost:8080      # Chat UI
open http://localhost:9090      # Prometheus
open http://localhost:3000      # Grafana (admin / admin)
```

---

## Default Users

| Username | Password | Role | Access |
|---|---|---|---|
| `admin` | `admin123` | ADMIN | Everything |
| `hr_manager` | `hr123` | HR_ADMIN | Metrics, dashboard, feedback |
| `employee1` | `emp123` | EMPLOYEE | Chat, search, feedback |

---

## API Endpoints by Module

### `auth` — Authentication
| Method | Path | Auth | Description |
|---|---|---|---|
| POST | `/api/auth/login` | None | Login → JWT token |

### `chat` — RAG Pipeline
| Method | Path | Auth | Description |
|---|---|---|---|
| POST | `/api/chat/ask` | EMPLOYEE+ | Full RAG pipeline — ask a question |
| POST | `/api/chat/stream` | EMPLOYEE+ | SSE streaming response (Flux) |
| GET | `/api/chat/sessions` | EMPLOYEE+ | List all session IDs |
| GET | `/api/chat/sessions/{id}` | EMPLOYEE+ | Session stats (buffer, summary, facts) |
| DELETE | `/api/chat/sessions/{id}` | EMPLOYEE+ | Delete a session |

### `search` — Retrieval Only
| Method | Path | Auth | Description |
|---|---|---|---|
| POST | `/api/search` | EMPLOYEE+ | Hybrid search without generation |

### `document` — Document Management
| Method | Path | Auth | Description |
|---|---|---|---|
| POST | `/api/documents/upload` | ADMIN | Upload and ingest a file |
| GET | `/api/documents` | ADMIN | List all ingested documents |
| DELETE | `/api/documents/{id}` | ADMIN | Delete a document |
| POST | `/api/documents/reingest` | ADMIN | Re-ingest from directory |

### `admin` — Operations
| Method | Path | Auth | Description |
|---|---|---|---|
| GET | `/api/admin/metrics` | HR_ADMIN+ | Request counts, error rate, latency |
| GET | `/api/admin/audit` | ADMIN | Recent JSONL audit log entries |
| GET | `/api/admin/dashboard` | HR_ADMIN+ | Combined metrics + audit |
| POST | `/api/admin/feedback` | EMPLOYEE+ | Submit rating (1–5) |

### `mcp` — Model Context Protocol (public)
| Method | Path | Auth | Description |
|---|---|---|---|
| GET | `/mcp/tools` | None | List 6 HR database tools |
| POST | `/mcp/tools/execute` | None | Execute a specific tool |
| POST | `/mcp/chat` | None | ReAct orchestrated NL query |
| GET | `/mcp/health` | None | MCP server health |

### `common` — System
| Method | Path | Auth | Description |
|---|---|---|---|
| GET | `/api/health` | None | Application health |
| GET | `/actuator/health` | None | Spring Boot health probes |
| GET | `/actuator/prometheus` | None | Prometheus metrics scrape |
| GET | `/h2-console/**` | None (dev only) | H2 database console |

---

## Project Structure

```
RagChatbotApp/
│
├── src/main/java/com/rag/
│   ├── RagChatbotApplication.java          # Entry point
│   │
│   ├── common/                             # Cross-cutting concerns
│   │   ├── config/
│   │   │   ├── AiConfig.java               # ChatClient bean
│   │   │   ├── AppConfig.java              # ObjectMapper, Caffeine, Executor
│   │   │   ├── AppProperties.java          # @ConfigurationProperties (app.*)
│   │   │   ├── GracefulShutdownConfig.java # 30s Tomcat drain
│   │   │   ├── SecurityConfig.java         # JWT filter chain, RBAC rules
│   │   │   └── WebConfig.java              # Interceptors, static resources
│   │   ├── controller/
│   │   │   ├── HealthController.java       # GET /api/health
│   │   │   └── UiController.java           # GET / → Thymeleaf index
│   │   ├── dto/
│   │   │   └── ErrorResponse.java          # Standard error envelope
│   │   ├── exception/
│   │   │   ├── BusinessException.java
│   │   │   ├── RateLimitExceededException.java
│   │   │   └── GlobalExceptionHandler.java # @RestControllerAdvice
│   │   ├── filter/
│   │   │   ├── RequestCorrelationFilter.java  # X-Correlation-Id + MDC
│   │   │   ├── SecurityHeadersFilter.java     # CSP, X-Frame-Options, etc.
│   │   │   ├── RateLimitFilter.java           # IP-based 120 req/min
│   │   │   └── RequestLoggingInterceptor.java # method/uri/status/latency
│   │   ├── scheduler/
│   │   │   └── ScheduledTasks.java         # Daily cleanup + 5-min health log
│   │   └── startup/
│   │       └── StartupValidator.java       # Warn on default JWT secret
│   │
│   ├── auth/                               # Authentication & JWT
│   │   ├── controller/AuthController.java  # POST /api/auth/login
│   │   ├── service/
│   │   │   ├── AuthService.java            # Credential validation
│   │   │   ├── JwtService.java             # Token generate/validate
│   │   │   └── UserDetailsServiceImpl.java # Spring Security bridge
│   │   ├── filter/JwtAuthenticationFilter.java  # Bearer token extraction
│   │   ├── entity/UserEntity.java          # UserDetails implementation
│   │   ├── repository/UserRepository.java  # In-memory user store
│   │   └── dto/{LoginRequest, LoginResponse}.java
│   │
│   ├── chat/                               # RAG pipeline
│   │   ├── controller/
│   │   │   ├── ChatController.java         # POST /api/chat/ask + sessions
│   │   │   └── StreamController.java       # POST /api/chat/stream (SSE)
│   │   ├── service/
│   │   │   ├── ChatService.java            # Full RAG pipeline + circuit breaker
│   │   │   └── MemoryService.java          # 3-layer memory (buffer/summary/facts)
│   │   ├── entity/SessionEntity.java       # Session + Exchange inner class
│   │   ├── repository/SessionRepository.java  # File-based JSON sessions
│   │   └── dto/{QuestionRequest, ChatResponse, StreamChunk,
│   │            SessionResponse, ConversationHistoryResponse}.java
│   │
│   ├── document/                           # Document ingestion
│   │   ├── controller/DocumentController.java  # upload/list/delete/reingest
│   │   ├── service/
│   │   │   ├── DocumentService.java        # Upload + metadata management
│   │   │   └── IngestionService.java       # ETL: load→split→embed→store
│   │   ├── entity/DocumentEntity.java
│   │   ├── repository/DocumentRepository.java  # In-memory metadata store
│   │   └── dto/{DocumentResponse, DocumentUploadRequest}.java
│   │
│   ├── search/                             # Hybrid retrieval + evaluation
│   │   ├── controller/SearchController.java    # POST /api/search
│   │   ├── service/
│   │   │   ├── RetrievalService.java       # BM25 + vector + RRF
│   │   │   └── EvaluationService.java      # LLM-as-judge scoring
│   │   └── dto/{SearchRequestDto, SearchResponseDto,
│   │            RetrievalResult, EvaluationResult}.java
│   │
│   ├── guardrail/                          # Content safety
│   │   ├── service/GuardrailService.java   # 6-category + PII detect/anonymize
│   │   └── dto/SafetyCheckResult.java
│   │
│   ├── mcp/                                # Model Context Protocol server
│   │   ├── controller/McpServerController.java  # /mcp/* endpoints
│   │   ├── service/
│   │   │   ├── McpToolRegistry.java        # 6 tool definitions
│   │   │   ├── McpToolExecutor.java        # Route tool calls to DB service
│   │   │   ├── McpDatabaseService.java     # NamedParameterJdbcTemplate queries
│   │   │   └── McpChatOrchestrator.java    # ReAct pattern loop
│   │   └── dto/{McpToolDefinition, McpToolCall, McpToolResult, McpQueryRequest}.java
│   │
│   └── admin/                              # Operations & observability
│       ├── controller/AdminController.java # metrics/audit/dashboard/feedback
│       ├── service/
│       │   ├── AuditService.java           # Thread-safe JSONL audit logger
│       │   ├── MetricsService.java         # AtomicInteger + Micrometer counters
│       │   └── FeedbackService.java        # JSONL feedback for fine-tuning
│       ├── entity/{AuditLogEntity, FeedbackEntity}.java
│       └── dto/FeedbackRequest.java
│
├── src/main/resources/
│   ├── application.yml                     # Shared config (all profiles)
│   ├── application-dev.yml                 # H2, DEBUG logging, H2 console
│   ├── application-prod.yml                # PostgreSQL, HikariCP, INFO logging
│   ├── logback-spring.xml                  # Structured JSON logging
│   ├── schema.sql                          # 6 HR tables (SERIAL primary keys)
│   ├── data.sql                            # 10 employees + sample HR data
│   └── templates/index.html               # Thymeleaf chat UI
│
├── src/test/java/com/rag/
│   └── RagChatbotApplicationTests.java     # Context load smoke test
│
├── data/
│   ├── documents/                          # Sample docs (auto-ingested on startup)
│   │   ├── company_policy.txt
│   │   └── technical_documentation.txt
│   ├── sessions/                           # JSON session files (runtime)
│   ├── uploads/                            # Uploaded documents (runtime)
│   └── audit.jsonl                         # Audit log (runtime)
│
├── infra/
│   ├── prometheus.yml                      # Prometheus scrape config
│   └── k8s/deployment.yml                 # Deployment + HPA + 3 probes
│
├── Dockerfile                              # Multi-stage maven build, non-root
├── docker-compose.yml                      # Full prod stack (6 services)
├── docker-compose-dev.yml                  # Dev stack (3 services)
├── .env.example                            # Environment variable template
├── owasp-suppressions.xml                  # CVE false-positive suppressions
└── pom.xml                                 # Maven — Spring AI BOM managed
```
