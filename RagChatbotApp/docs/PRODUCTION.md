# Production — Deployment, Resilience & Operations

---

## Docker Compose Deployment

### Dev Stack (`docker-compose-dev.yml`)

3 services — app uses H2 in-memory, no external database needed.

```bash
# Start
docker-compose -f docker-compose-dev.yml up -d

# Pull AI models into the Ollama container (one-time)
docker exec rag-ollama-dev ollama pull mistral
docker exec rag-ollama-dev ollama pull nomic-embed-text

# Verify
curl http://localhost:8080/api/health
curl http://localhost:8080/mcp/health

# Logs
docker-compose -f docker-compose-dev.yml logs -f app

# Stop
docker-compose -f docker-compose-dev.yml down
```

### Full Prod Stack (`docker-compose.yml`)

6 services: app + PostgreSQL + ChromaDB + Ollama + Prometheus + Grafana.

```bash
# 1. Configure secrets
cp .env.example .env
# Edit .env:
#   JWT_SECRET_KEY=<openssl rand -base64 48>
#   DATABASE_PASSWORD=<strong-password>

# 2. Start all services
docker-compose up -d

# 3. Pull models
docker exec rag-ollama ollama pull mistral
docker exec rag-ollama ollama pull nomic-embed-text

# 4. Verify
curl http://localhost:8080/api/health
curl http://localhost:9090/targets          # Prometheus — check app is UP
open http://localhost:3000                  # Grafana (admin / admin)

# 5. Ingest documents (first time)
TOKEN=$(curl -s -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"admin","password":"admin123"}' | jq -r .accessToken)

curl -X POST "http://localhost:8080/api/documents/reingest" \
  -H "Authorization: Bearer $TOKEN"
```

### Service Ports

| Service | Port | Purpose |
|---|---|---|
| app | 8080 | Spring Boot application |
| postgres | 5432 | PostgreSQL (internal only in prod) |
| chromadb | 8000 | Vector store |
| ollama | 11434 | LLM inference |
| prometheus | 9090 | Metrics scraping |
| grafana | 3000 | Dashboards |

---

## Kubernetes Deployment

### Apply the manifests

```bash
# Create namespace
kubectl create namespace rag-chatbot

# Create secrets
kubectl create secret generic rag-secrets \
  --from-literal=jwt-secret=$(openssl rand -base64 48) \
  --from-literal=db-password=your-secure-password \
  -n rag-chatbot

# Deploy
kubectl apply -f infra/k8s/deployment.yml -n rag-chatbot

# Verify
kubectl get pods -n rag-chatbot
kubectl get hpa -n rag-chatbot
```

### What's in `infra/k8s/deployment.yml`

**Rolling update** — zero downtime deploys:
```yaml
strategy:
  type: RollingUpdate
  rollingUpdate:
    maxSurge: 1        # one extra pod during update
    maxUnavailable: 0  # never reduce below desired count
```

**3 health probes:**
```yaml
# Startup — wait up to 5 minutes for Spring Boot to start
startupProbe:
  httpGet: { path: /actuator/health/liveness, port: 8080 }
  failureThreshold: 30
  periodSeconds: 10

# Liveness — restart pod if unhealthy
livenessProbe:
  httpGet: { path: /actuator/health/liveness, port: 8080 }
  initialDelaySeconds: 30
  periodSeconds: 15

# Readiness — remove from load balancer if not ready
readinessProbe:
  httpGet: { path: /actuator/health/readiness, port: 8080 }
  initialDelaySeconds: 20
  periodSeconds: 10
```

**HPA — Horizontal Pod Autoscaler:**
```yaml
minReplicas: 2
maxReplicas: 10
metrics:
  - CPU utilization > 70%  → scale up
  - Memory utilization > 80% → scale up
```

**Resource limits:**
```yaml
resources:
  requests: { memory: 512Mi, cpu: 250m }
  limits:   { memory: 1Gi,   cpu: 1000m }
```

---

## Resilience Patterns

### Circuit Breaker (Resilience4j)

Wraps all Ollama LLM calls in `ChatService.ask()`.

```
States:
  CLOSED   → normal operation, requests pass through
  OPEN     → Ollama is failing, fallback called immediately (no wait)
  HALF_OPEN → test with limited requests to see if Ollama recovered

Configuration (application.yml):
  sliding-window-size: 10          # evaluate last 10 calls
  failure-rate-threshold: 50       # open if 50%+ fail
  wait-duration-in-open-state: 30s # wait 30s before trying again
  permitted-calls-in-half-open: 3  # test with 3 calls
```

**Fallback response** (user sees this when circuit is open):
```
"The AI service is temporarily unavailable. Please try again in a moment."
```

**Monitoring:** Resilience4j exposes metrics to Micrometer → Prometheus:
```
resilience4j_circuitbreaker_state{name="ollama"} 0  # 0=CLOSED, 1=OPEN, 2=HALF_OPEN
resilience4j_circuitbreaker_failure_rate{name="ollama"}
```

### Retry

```yaml
resilience4j.retry.instances.ollama:
  max-attempts: 3
  wait-duration: 1s
  retry-exceptions:
    - java.io.IOException
    - org.springframework.web.client.ResourceAccessException
```

Retries happen transparently before the circuit breaker counts a failure.

### Rate Limiting

Two layers:
1. **IP-based** (`RateLimitFilter`): 120 req/min per IP — protects the whole app
2. **Resilience4j** (`chat-api` instance): 60 req/min — protects the LLM specifically

### Graceful Shutdown

```
SIGTERM received
  │
  ├─ Tomcat connector paused (stops accepting new connections)
  ├─ In-flight requests continue processing
  ├─ ThreadPoolExecutor.awaitTermination(30 seconds)
  │    If requests complete within 30s → clean shutdown
  │    If not → shutdownNow() (interrupt threads)
  └─ Spring context closes (beans destroyed, connections released)
```

Kubernetes sends SIGTERM before removing the pod from the load balancer. The 30s drain ensures no requests are dropped during rolling updates.

---

## Monitoring & Alerting

### Prometheus Metrics

Key metrics exposed at `/actuator/prometheus`:

| Metric | Type | Description |
|---|---|---|
| `rag_requests_total` | Counter | Total RAG chat requests |
| `rag_requests_errors` | Counter | Total errors |
| `rag_request_duration_seconds` | Timer | Request latency histogram |
| `resilience4j_circuitbreaker_state` | Gauge | Circuit breaker state (0/1/2) |
| `resilience4j_circuitbreaker_failure_rate` | Gauge | Failure rate % |
| `jvm_memory_used_bytes` | Gauge | JVM heap usage |
| `jvm_threads_live_threads` | Gauge | Active thread count |
| `http_server_requests_seconds` | Timer | Spring MVC request latency |
| `cache_gets_total` | Counter | Caffeine cache hits/misses |

### Recommended Grafana Alerts

```yaml
# Alert: High error rate
expr: rate(rag_requests_errors[5m]) / rate(rag_requests_total[5m]) > 0.05
for: 2m
severity: warning
message: "RAG error rate > 5% for 2 minutes"

# Alert: Circuit breaker open
expr: resilience4j_circuitbreaker_state{name="ollama"} == 1
for: 30s
severity: critical
message: "Ollama circuit breaker is OPEN — LLM unavailable"

# Alert: High latency
expr: histogram_quantile(0.95, rate(rag_request_duration_seconds_bucket[5m])) > 10
for: 5m
severity: warning
message: "P95 latency > 10 seconds"

# Alert: Rate limit spike (potential attack)
expr: rate(http_server_requests_seconds_count{status="429"}[5m]) > 10
for: 1m
severity: warning
message: "429 rate limit responses spiking — possible attack"
```

### Audit Log

Every question, login, and admin action is written to `./data/audit.jsonl`:

```json
{"id":"uuid","timestamp":"2026-05-11T10:23:45Z","event":"question_asked","userId":"employee1","role":"ROLE_EMPLOYEE","extras":{"question":"What is the vacation policy?","sessionId":"sess-abc123"}}
{"id":"uuid","timestamp":"2026-05-11T10:23:44Z","event":"login","userId":"employee1","role":"ROLE_EMPLOYEE","extras":{"success":true}}
```

Query recent entries:
```bash
TOKEN=...
curl -H "Authorization: Bearer $TOKEN" \
  "http://localhost:8080/api/admin/audit?limit=50"
```

---

## Performance Tuning

### JVM

```bash
# In Dockerfile / K8s env:
-XX:+UseContainerSupport      # respect container memory limits
-XX:MaxRAMPercentage=75.0     # use 75% of container RAM for heap
-XX:+UseG1GC                  # G1 garbage collector (default Java 21)
```

### Virtual Threads (Java 21)

```yaml
# application.yml
spring.threads.virtual.enabled: true
```

Enables Project Loom virtual threads for all Spring MVC request handling. Each request gets a lightweight virtual thread instead of a platform thread — dramatically improves throughput for I/O-bound workloads (LLM calls, DB queries).

### Caffeine Cache

```yaml
spring.cache.caffeine.spec: maximumSize=500,expireAfterWrite=300s
```

Caches repeated identical queries for 5 minutes. Check hit rate:
```bash
curl http://localhost:8080/actuator/metrics/cache.gets
```

### ChromaDB

- Keep ChromaDB on the same host or same VPC as the app — network latency dominates embedding search time
- For high traffic: use ChromaDB's HTTP API with connection pooling

### Ollama

- Use GPU if available — Mistral 7B on CPU takes 3–8s per response, on GPU 0.5–1s
- For production: consider OpenAI API or AWS Bedrock (swap 2 lines — see ARCHITECTURE.md)

### PostgreSQL (prod)

```yaml
# application-prod.yml
spring.datasource.hikari:
  maximum-pool-size: 20    # tune based on DB server capacity
  minimum-idle: 5
  connection-timeout: 30000
  idle-timeout: 600000
  max-lifetime: 1800000
```

---

## Scaling

### Horizontal Scaling Considerations

The app is **mostly stateless** — JWT tokens carry all auth state. The only stateful components are:

| Component | State | Scale-out strategy |
|---|---|---|
| Session files (`./data/sessions/`) | Per-session JSON | Move to Redis (swap `SessionRepository`) |
| BM25 index (in-memory) | Document corpus | Rebuild on startup from VectorStore |
| Audit JSONL (`./data/audit.jsonl`) | Append-only log | Move to centralized logging (ELK, CloudWatch) |
| User store (in-memory) | 3 default users | Move to database (swap `UserRepository`) |

For 2–3 replicas: use a shared volume for session files (NFS/EFS).
For 4+ replicas: swap `SessionRepository` to Redis.

### Load Balancer Health Check

```
GET /actuator/health/readiness
→ 200 OK: {"status": "UP"}   ← include in load balancer rotation
→ 503 Service Unavailable    ← remove from rotation
```
