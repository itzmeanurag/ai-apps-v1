# Complete Guide — Install, Run, Test, Configure

---

## Prerequisites

| Tool | Version | Install |
|---|---|---|
| Java | 21+ | https://adoptium.net or `sdk install java 21-tem` |
| Maven | 3.9+ | Included as `./mvnw` wrapper — no install needed |
| Ollama | latest | https://ollama.ai |
| Docker | 24+ | https://docker.com |
| Docker Compose | 2.x | Included with Docker Desktop |

Verify:
```bash
java -version        # openjdk 21...
./mvnw -version      # Apache Maven 3.9...
ollama --version     # ollama version 0.x.x
docker --version     # Docker version 24...
```

---

## Installation

```bash
# 1. Clone the repository
git clone <repo-url>
cd RagChatbotApp

# 2. Pull AI models (one-time, ~4.3 GB)
ollama pull mistral
ollama pull nomic-embed-text

# 3. Start ChromaDB
docker run -d -p 8000:8000 --name chromadb chromadb/chroma

# 4. Copy environment template
cp .env.example .env
# Open .env and set JWT_SECRET_KEY to a random string (32+ chars)
# For dev, the default is fine — StartupValidator will warn you

# 5. Build (downloads dependencies, ~2 min first time)
./mvnw clean package -DskipTests
```

---

## Running

### Dev mode (H2 in-memory, auto-ingest sample docs)

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

App starts at http://localhost:8080. H2 console at http://localhost:8080/h2-console.

### Prod mode (PostgreSQL required)

```bash
export SPRING_PROFILES_ACTIVE=prod
export JWT_SECRET_KEY=your-secret-here
export DATABASE_URL=jdbc:postgresql://localhost:5432/ragdb
export DATABASE_USERNAME=raguser
export DATABASE_PASSWORD=your-db-password

./mvnw spring-boot:run
```

### Docker Compose (recommended)

```bash
# Dev stack
docker-compose -f docker-compose-dev.yml up -d

# Full prod stack
docker-compose up -d
```

---

## Testing the API with curl

### Step 1 — Get a token

```bash
# Employee login
TOKEN=$(curl -s -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"employee1","password":"emp123"}' \
  | jq -r .accessToken)

echo $TOKEN

# Admin login
ADMIN_TOKEN=$(curl -s -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"admin","password":"admin123"}' \
  | jq -r .accessToken)
```

### Step 2 — Ask a question (RAG pipeline)

```bash
curl -s -X POST http://localhost:8080/api/chat/ask \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "message": "What is the vacation policy for employees with 3 years of service?",
    "sessionId": "my-session-001"
  }' | jq .
```

Response:
```json
{
  "answer": "Employees with 3-5 years of service accrue 20 days of PTO per year...",
  "sessionId": "my-session-001",
  "sources": [
    {"id": "chunk-000001", "source": "company_policy.txt", "score": 0.8234}
  ],
  "quality": {
    "relevance": 0.92,
    "groundedness": 0.88,
    "overall": 0.90,
    "passed": true
  },
  "cached": false,
  "confidence": 0.82,
  "latencyMs": 1456
}
```

### Step 3 — Streaming response (SSE)

```bash
curl -s -N -X POST http://localhost:8080/api/chat/stream \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -H "Accept: text/event-stream" \
  -d '{"message": "Summarize the remote work policy"}'
# Tokens stream to terminal one by one
```

### Step 4 — Search without generation

```bash
curl -s -X POST http://localhost:8080/api/search \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"query": "sick leave policy", "topK": 3}' | jq .
```

### Step 5 — Session management

```bash
# List sessions
curl -s -H "Authorization: Bearer $TOKEN" \
  http://localhost:8080/api/chat/sessions | jq .

# Get session stats
curl -s -H "Authorization: Bearer $TOKEN" \
  http://localhost:8080/api/chat/sessions/my-session-001 | jq .

# Delete session
curl -s -X DELETE -H "Authorization: Bearer $TOKEN" \
  http://localhost:8080/api/chat/sessions/my-session-001 | jq .
```

### Step 6 — Document management (admin)

```bash
# Upload a document
curl -s -X POST http://localhost:8080/api/documents/upload \
  -H "Authorization: Bearer $ADMIN_TOKEN" \
  -F "file=@/path/to/your/document.txt" | jq .

# List documents
curl -s -H "Authorization: Bearer $ADMIN_TOKEN" \
  http://localhost:8080/api/documents | jq .

# Re-ingest from directory
curl -s -X POST \
  "http://localhost:8080/api/documents/reingest?directory=./data/documents" \
  -H "Authorization: Bearer $ADMIN_TOKEN" | jq .

# Delete a document
curl -s -X DELETE -H "Authorization: Bearer $ADMIN_TOKEN" \
  http://localhost:8080/api/documents/doc-id-here | jq .
```

### Step 7 — Admin operations

```bash
# Metrics (HR_ADMIN or ADMIN)
HR_TOKEN=$(curl -s -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"hr_manager","password":"hr123"}' | jq -r .accessToken)

curl -s -H "Authorization: Bearer $HR_TOKEN" \
  http://localhost:8080/api/admin/metrics | jq .

# Audit log (ADMIN only)
curl -s -H "Authorization: Bearer $ADMIN_TOKEN" \
  "http://localhost:8080/api/admin/audit?limit=20" | jq .

# Dashboard
curl -s -H "Authorization: Bearer $HR_TOKEN" \
  http://localhost:8080/api/admin/dashboard | jq .

# Submit feedback
curl -s -X POST http://localhost:8080/api/admin/feedback \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "sessionId": "my-session-001",
    "question": "What is the vacation policy?",
    "answer": "Employees with 3-5 years accrue 20 days...",
    "rating": 5,
    "comment": "Very helpful and accurate"
  }' | jq .
```

### Step 8 — MCP tools (no auth required)

```bash
# List tools
curl -s http://localhost:8080/mcp/tools | jq .

# Execute a tool
curl -s -X POST http://localhost:8080/mcp/tools/execute \
  -H "Content-Type: application/json" \
  -d '{
    "toolName": "employee_info",
    "arguments": {"department": "Engineering", "status": "ACTIVE"}
  }' | jq .

# Natural language query (ReAct)
curl -s -X POST http://localhost:8080/mcp/chat \
  -H "Content-Type: application/json" \
  -d '{"query": "How many employees are in each department?"}' | jq .

# Team stats
curl -s -X POST http://localhost:8080/mcp/tools/execute \
  -H "Content-Type: application/json" \
  -d '{"toolName": "team_stats", "arguments": {}}' | jq .
```

### Step 9 — Health & metrics

```bash
# Application health
curl -s http://localhost:8080/api/health | jq .

# Spring Boot actuator health
curl -s http://localhost:8080/actuator/health | jq .

# Prometheus metrics (raw)
curl -s http://localhost:8080/actuator/prometheus | grep rag_

# Change log level at runtime
curl -s -X POST http://localhost:8080/actuator/loggers/com.rag \
  -H "Content-Type: application/json" \
  -d '{"configuredLevel": "DEBUG"}'
```

---

## Configuration Reference

All settings live in `application.yml` under the `app.*` namespace, bound to `AppProperties`.

### JWT

| Property | Default | Description |
|---|---|---|
| `app.jwt.secret` | `change-me-...` | HMAC-SHA256 signing key (32+ chars required) |
| `app.jwt.expiration-minutes` | `60` | Token lifetime in minutes |

### Retrieval

| Property | Default | Description |
|---|---|---|
| `app.retrieval.top-k` | `5` | Documents to retrieve per search |
| `app.retrieval.rrf-k` | `60` | RRF fusion constant (higher = less rank-sensitive) |
| `app.retrieval.bm25-weight` | `0.4` | BM25 contribution to fusion score |
| `app.retrieval.vector-weight` | `0.6` | Vector search contribution |
| `app.retrieval.similarity-threshold` | `0.3` | Minimum confidence to use retrieved docs |

### Ingestion

| Property | Default | Description |
|---|---|---|
| `app.ingestion.documents-path` | `./data/documents` | Directory to auto-ingest on startup |
| `app.ingestion.chunk-size` | `512` | Token chunk size for splitting |
| `app.ingestion.auto-ingest` | `true` | Ingest on startup |

### Guardrails

| Property | Default | Description |
|---|---|---|
| `app.guardrails.enable-content-safety` | `true` | Enable 6-category regex check |
| `app.guardrails.enable-pii-detection` | `true` | Enable PII detection |
| `app.guardrails.enable-pii-anonymization` | `true` | Replace PII with `[TYPE]` |
| `app.guardrails.enable-output-scanning` | `true` | Scan LLM output |
| `app.guardrails.max-input-length` | `2000` | Truncate inputs longer than this |

### Memory

| Property | Default | Description |
|---|---|---|
| `app.memory.buffer-size` | `6` | Max exchanges in buffer layer |
| `app.memory.summary-threshold` | `4` | Compress when buffer exceeds this |
| `app.memory.max-key-facts` | `20` | Max facts to keep per session |
| `app.memory.session-dir` | `./data/sessions` | Where to store session JSON files |
| `app.memory.session-age-days` | `30` | Delete sessions older than this |

### Ollama

| Property | Default | Description |
|---|---|---|
| `spring.ai.ollama.base-url` | `http://localhost:11434` | Ollama server URL |
| `spring.ai.ollama.chat.model` | `mistral` | LLM model name |
| `spring.ai.ollama.embedding.model` | `nomic-embed-text` | Embedding model name |

### ChromaDB

| Property | Default | Description |
|---|---|---|
| `spring.ai.vectorstore.chroma.host` | `localhost` | ChromaDB host |
| `spring.ai.vectorstore.chroma.port` | `8000` | ChromaDB port |
| `spring.ai.vectorstore.chroma.collection-name` | `rag_documents` | Collection name |

---

## Profiles

| Profile | Database | Logging | H2 Console | SQL Init |
|---|---|---|---|---|
| `dev` (default) | H2 in-memory | DEBUG | Enabled at `/h2-console` | `schema.sql` + `data.sql` |
| `prod` | PostgreSQL + HikariCP | INFO | Disabled | `validate` (Hibernate) |

Activate:
```bash
# Dev
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev

# Prod
SPRING_PROFILES_ACTIVE=prod ./mvnw spring-boot:run
```

---

## Troubleshooting

### App won't start — ChromaDB connection refused

```
Error: Connection refused to localhost:8000
```

ChromaDB is not running. Start it:
```bash
docker run -d -p 8000:8000 --name chromadb chromadb/chroma
```

Or disable vector store initialization in dev:
```yaml
# application-dev.yml
spring.ai.vectorstore.chroma.initialize-schema: false
```

### App won't start — Ollama connection refused

```
Error: Connection refused to localhost:11434
```

Ollama is not running. Start it:
```bash
ollama serve
```

### No answers — "No relevant documents found"

Documents haven't been ingested. Either:
1. Wait for auto-ingest to complete (check logs for "Auto-ingest complete")
2. Manually trigger: `POST /api/documents/reingest` (admin token required)
3. Check `./data/documents/` has `.txt`, `.pdf`, or `.md` files

### JWT token expired

```json
{"status": 401, "error": "Unauthorized", "message": "Could not validate credentials"}
```

Re-authenticate:
```bash
TOKEN=$(curl -s -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"employee1","password":"emp123"}' | jq -r .accessToken)
```

### H2 console shows empty tables

SQL init runs after JPA. Ensure `defer-datasource-initialization: true` is set in `application-dev.yml` (it is by default).

### Circuit breaker open — LLM unavailable

```json
{"answer": "The AI service is temporarily unavailable. Please try again in a moment."}
```

Ollama is down or overloaded. Check:
```bash
curl http://localhost:11434/api/tags   # should list models
ollama ps                              # check if model is loaded
```

### Rate limit 429

```json
{"status": 429, "error": "Too Many Requests"}
```

You've exceeded 120 requests/minute from your IP. Wait 60 seconds.

### Startup warning about JWT secret

```
⚠ SECURITY WARNING: Default JWT secret is in use!
```

Set `JWT_SECRET_KEY` environment variable or update `app.jwt.secret` in your `.env` file. This is only a warning in dev — it does not prevent startup.

### Build fails — OWASP CVE found

```
[ERROR] One or more dependencies were identified with vulnerabilities that have a CVSS score >= 7
```

A dependency has a known HIGH severity CVE. Options:
1. Update the dependency to a patched version
2. Add a suppression to `owasp-suppressions.xml` if it's a false positive
3. Skip the check temporarily: `./mvnw package -DskipTests -Ddependency-check.skip=true`
