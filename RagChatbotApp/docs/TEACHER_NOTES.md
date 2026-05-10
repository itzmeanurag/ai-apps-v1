# Teacher Notes — Concepts Explained Simply

Each concept is explained in plain language first, then shown in the actual code.

---

## Circuit Breaker (Resilience4j)

### The idea

Imagine a light switch that trips automatically when the power surges. A circuit breaker does the same for software — when a downstream service (Ollama) keeps failing, the breaker "trips open" and stops sending requests to it. Instead of waiting for timeouts on every call, it immediately returns a fallback response. After a cooldown period it tries again.

### Three states

```
CLOSED ──(failures > 50%)──► OPEN ──(30s wait)──► HALF_OPEN
  ▲                                                    │
  └──────────────(3 test calls succeed)────────────────┘
```

- **CLOSED** — normal. Requests go through. Failures are counted.
- **OPEN** — tripped. All requests immediately get the fallback. No waiting.
- **HALF_OPEN** — testing. 3 requests allowed through. If they succeed → CLOSED. If they fail → back to OPEN.

### In this codebase

```java
// ChatService.java
@CircuitBreaker(name = "ollama", fallbackMethod = "fallbackAsk")
@Retry(name = "ollama")
public ChatResponse ask(QuestionRequest request, String userId) {
    // calls Ollama via ChatClient
}

// Called automatically when circuit is OPEN
public ChatResponse fallbackAsk(QuestionRequest request, String userId, Throwable t) {
    return ChatResponse.builder()
        .answer("The AI service is temporarily unavailable. Please try again.")
        .build();
}
```

```yaml
# application.yml
resilience4j.circuitbreaker.instances.ollama:
  sliding-window-size: 10        # look at last 10 calls
  failure-rate-threshold: 50     # trip if 50%+ fail
  wait-duration-in-open-state: 30s
```

### Why it matters

Without a circuit breaker, if Ollama goes down, every chat request waits for a 30-second timeout before failing. With the circuit breaker, after 5 failures the breaker opens and all subsequent requests fail instantly with a friendly message. The system stays responsive even when a dependency is down.

---

## Graceful Shutdown

### The idea

When you stop a server, there are usually requests in flight — users waiting for answers. A hard stop (`kill -9`) drops those connections immediately. Graceful shutdown says: "stop accepting new requests, but finish the ones already in progress, then shut down."

### The 30-second drain

```
SIGTERM received (Kubernetes sends this before killing the pod)
  │
  ├─ Tomcat connector.pause()
  │    → New connections get "connection refused"
  │    → In-flight requests continue processing
  │
  ├─ ThreadPoolExecutor.awaitTermination(30 seconds)
  │    → Wait up to 30s for all threads to finish
  │    → If done early → clean shutdown
  │    → If 30s exceeded → shutdownNow() (interrupt threads)
  │
  └─ Spring context closes
       → @PreDestroy methods called
       → Database connections released
       → File handles closed
```

### In this codebase

```java
// GracefulShutdownConfig.java
public class GracefulShutdownHandler
        implements TomcatConnectorCustomizer, ApplicationListener<ContextClosedEvent> {

    @Override
    public void onApplicationEvent(ContextClosedEvent event) {
        connector.pause();  // stop accepting new connections
        ThreadPoolExecutor pool = (ThreadPoolExecutor) connector
            .getProtocolHandler().getExecutor();
        pool.shutdown();
        pool.awaitTermination(30, TimeUnit.SECONDS);  // drain
    }
}
```

```yaml
# application.yml
server.shutdown: graceful
spring.lifecycle.timeout-per-shutdown-phase: 30s
```

### Why it matters in Kubernetes

Kubernetes sends SIGTERM, waits `terminationGracePeriodSeconds` (default 30s), then sends SIGKILL. Without graceful shutdown, rolling updates drop in-flight requests. With it, the pod finishes its work before dying — zero dropped requests during deploys.

---

## Rate Limiting

### The idea

Rate limiting controls how many requests a client can make in a time window. It protects the server from being overwhelmed — whether by a bug in a client, a scraper, or a deliberate attack.

### Two layers in this app

**Layer 1 — IP-based (RateLimitFilter):** 120 requests per minute per IP address. Applies to all `/api/**` paths. Returns HTTP 429 before any auth check.

**Layer 2 — Resilience4j (chat-api):** 60 requests per minute for the LLM endpoint specifically. Protects Ollama from being overloaded.

### Sliding window algorithm

```
Time window: 60 seconds
Max requests: 120

IP: 192.168.1.1
  10:00:00 → request 1   (count: 1,  window start: 10:00:00)
  10:00:01 → request 2   (count: 2)
  ...
  10:00:30 → request 120 (count: 120)
  10:00:31 → request 121 → BLOCKED (429)
  10:01:01 → window resets (60s since 10:00:00) → count: 1
```

### In this codebase

```java
// RateLimitFilter.java
private record WindowEntry(AtomicInteger count, long windowStart) {}
private final Map<String, WindowEntry> ipWindows = new ConcurrentHashMap<>();

WindowEntry entry = ipWindows.compute(ip, (k, existing) -> {
    if (existing == null || now - existing.windowStart() > WINDOW_MS) {
        return new WindowEntry(new AtomicInteger(1), now);  // new window
    }
    existing.count().incrementAndGet();
    return existing;
});

if (entry.count().get() > MAX_REQUESTS_PER_MINUTE) {
    response.setStatus(429);
    response.getWriter().write("{\"error\": \"Rate limit exceeded\"}");
    return;  // stop here, don't call chain.doFilter()
}
```

`ConcurrentHashMap.compute()` is atomic — no race condition even with thousands of concurrent requests.

---

## Security Headers

### The idea

Security headers are HTTP response headers that tell the browser how to behave when displaying your page. They defend against common web attacks without any application logic changes.

### Headers this app sets

```
X-Content-Type-Options: nosniff
```
Prevents the browser from guessing the content type. Without this, a browser might execute a `.txt` file as JavaScript if it looks like JS.

```
X-Frame-Options: DENY
```
Prevents your page from being embedded in an `<iframe>` on another site. Blocks clickjacking attacks where an attacker overlays your page invisibly and tricks users into clicking things.

```
X-XSS-Protection: 1; mode=block
```
Tells older browsers to block pages that look like they contain XSS attacks.

```
Referrer-Policy: strict-origin-when-cross-origin
```
Controls how much URL information is sent in the `Referer` header. Prevents leaking sensitive URL parameters to third-party sites.

```
Content-Security-Policy: default-src 'self'; script-src 'self'
```
The most powerful header. Tells the browser to only load resources (scripts, styles, images) from your own domain. Blocks inline scripts and external script injection — the main XSS vector.

### In this codebase

```java
// SecurityHeadersFilter.java — runs on every response
response.setHeader("X-Content-Type-Options",    "nosniff");
response.setHeader("X-Frame-Options",           "DENY");
response.setHeader("X-XSS-Protection",          "1; mode=block");
response.setHeader("Referrer-Policy",           "strict-origin-when-cross-origin");
response.setHeader("Content-Security-Policy",
    "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'");
```

`'unsafe-inline'` is allowed for styles because the Thymeleaf UI uses inline styles. In a production app with a proper CSS file, remove `'unsafe-inline'`.

---

## Docker Multi-Stage Build

### The idea

A Docker image for a Java app needs Maven and the JDK to build, but only the JRE to run. A multi-stage build uses two Docker images: a fat "builder" image that compiles the code, and a slim "runtime" image that only contains what's needed to run it.

### Result

```
Builder image:  maven:3.9-eclipse-temurin-21-alpine  ~500 MB
Runtime image:  eclipse-temurin:21-jre-alpine         ~180 MB
Final image:    rag-chatbot-app:1.0.0                 ~250 MB (JRE + JAR)
```

Without multi-stage: ~700 MB image. With multi-stage: ~250 MB. Smaller images pull faster, have a smaller attack surface, and cost less to store.

### In this codebase

```dockerfile
# Dockerfile

# ── Stage 1: Build ────────────────────────────────────────────────
FROM maven:3.9-eclipse-temurin-21-alpine AS builder
WORKDIR /build

# Cache dependencies first (only re-runs if pom.xml changes)
COPY pom.xml .
RUN mvn dependency:go-offline -q

# Build (only re-runs if source changes)
COPY src ./src
RUN mvn clean package -DskipTests -q

# ── Stage 2: Runtime ──────────────────────────────────────────────
FROM eclipse-temurin:21-jre-alpine AS runtime

# Security: non-root user
RUN addgroup -S raggroup && adduser -S raguser -G raggroup
WORKDIR /app

# Only copy the JAR from the builder stage
COPY --from=builder /build/target/rag-chatbot-app-*.jar app.jar

USER raguser  # never run as root
EXPOSE 8080
ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-jar", "app.jar"]
```

### Layer caching

The `COPY pom.xml` + `RUN mvn dependency:go-offline` step is separated from `COPY src`. Docker caches each layer. If you only change source code (not `pom.xml`), the dependency download step is skipped — builds go from 3 minutes to 30 seconds.

---

## Kubernetes Health Probes

### The idea

Kubernetes needs to know three things about your pod:
1. Has it finished starting up? (startup probe)
2. Is it still alive? (liveness probe)
3. Is it ready to receive traffic? (readiness probe)

These are separate because a pod can be alive but not ready (still warming up caches), or ready but then become unhealthy (memory leak, deadlock).

### Three probes

```
Startup probe:
  "Has the app finished starting?"
  → Checked every 10s, up to 30 times (5 minutes total)
  → If it never passes: pod is killed and restarted
  → Spring Boot can take 60-90s to start with Ollama connection

Liveness probe:
  "Is the app still functioning?"
  → Checked every 15s after startup
  → If it fails 3 times: pod is killed and restarted
  → Catches: deadlocks, infinite loops, OOM

Readiness probe:
  "Should traffic be sent to this pod?"
  → Checked every 10s
  → If it fails: pod is removed from the load balancer (but NOT restarted)
  → Catches: temporary overload, warming up, dependency unavailable
```

### In this codebase

```yaml
# infra/k8s/deployment.yml
startupProbe:
  httpGet:
    path: /actuator/health/liveness
    port: 8080
  failureThreshold: 30   # 30 × 10s = 5 minutes to start
  periodSeconds: 10

livenessProbe:
  httpGet:
    path: /actuator/health/liveness
    port: 8080
  initialDelaySeconds: 30
  periodSeconds: 15
  failureThreshold: 3    # 3 failures → restart

readinessProbe:
  httpGet:
    path: /actuator/health/readiness
    port: 8080
  initialDelaySeconds: 20
  periodSeconds: 10
  failureThreshold: 3    # 3 failures → remove from load balancer
```

Spring Boot Actuator exposes `/actuator/health/liveness` and `/actuator/health/readiness` automatically when `management.endpoint.health.probes.enabled: true`.

---

## Caffeine Cache

### The idea

Caffeine is an in-memory cache — a fast lookup table that stores results so you don't have to recompute them. It's like a sticky note: write the answer once, read it many times.

This app uses Caffeine as a response cache. If two users ask the same question within 5 minutes, the second user gets the cached answer instantly instead of waiting for the full RAG pipeline (1–3 seconds).

### How it works

```
Request 1: "What is the vacation policy?"
  → Cache MISS → run full RAG pipeline (1.5s) → store in cache → return answer

Request 2 (same question, 2 minutes later): "What is the vacation policy?"
  → Cache HIT → return cached answer (< 1ms)

Request 3 (6 minutes later): "What is the vacation policy?"
  → Cache MISS (expired after 5 minutes) → run full RAG pipeline → store → return
```

### Configuration

```yaml
# application.yml
spring.cache.type: caffeine
spring.cache.caffeine.spec: maximumSize=500,expireAfterWrite=300s
```

- `maximumSize=500` — evict least-recently-used entries when cache exceeds 500 items
- `expireAfterWrite=300s` — entries expire 5 minutes after being written

### In this codebase

```java
// AppConfig.java
@Bean
public CacheManager cacheManager() {
    CaffeineCacheManager manager = new CaffeineCacheManager();
    manager.setCaffeine(
        Caffeine.newBuilder()
            .maximumSize(500)
            .expireAfterWrite(Duration.ofSeconds(300))
            .recordStats()  // enables cache hit/miss metrics
    );
    return manager;
}
```

Check cache performance:
```bash
curl http://localhost:8080/actuator/metrics/cache.gets
# Shows hits vs misses
```

---

## Async Thread Pools

### The idea

Some work doesn't need to happen before the user gets their response — writing audit logs, recording metrics, sending notifications. Doing this work on the request thread makes the user wait unnecessarily. An async thread pool runs this work in the background on a separate thread.

### The problem with @Async self-invocation

```java
// WRONG — self-invocation bypasses the Spring proxy
@Service
public class AuditService {
    @Async
    public void logQuestion(String userId, String question) {
        log("question_asked", userId, ...);  // calls log() on 'this'
    }

    @Async
    public void log(String event, ...) {
        // This runs SYNCHRONOUSLY because Spring's @Async proxy
        // is bypassed when called from within the same bean
    }
}
```

```java
// CORRECT — inline the work, no self-invocation
@Service
public class AuditService {
    @Async("ragTaskExecutor")
    public void logQuestion(String userId, String question) {
        // Build and write the entry directly here
        AuditLogEntity entry = buildEntry("question_asked", userId, ...);
        writeEntry(entry);  // private method, not @Async
    }
}
```

### Thread pool configuration

```java
// AppConfig.java
@Bean(name = "ragTaskExecutor")
public Executor ragTaskExecutor() {
    ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
    executor.setCorePoolSize(4);    // always 4 threads ready
    executor.setMaxPoolSize(16);    // scale up to 16 under load
    executor.setQueueCapacity(100); // buffer 100 tasks before rejecting
    executor.setThreadNamePrefix("rag-async-");
    executor.initialize();
    return executor;
}
```

### What runs async in this app

| Method | Thread pool | Why async |
|---|---|---|
| `AuditService.log()` | `ragTaskExecutor` | Disk I/O — don't block request thread |
| `AuditService.logQuestion()` | `ragTaskExecutor` | Same |
| `AuditService.logAuth()` | `ragTaskExecutor` | Same |
| `FeedbackService.recordFeedback()` | `ragTaskExecutor` | Disk I/O |
| `IngestionService.ingestFileAsync()` | `ragTaskExecutor` | CPU + I/O intensive |

The request thread handles: auth, guardrails, retrieval, LLM call, response.
The async thread handles: audit logging, feedback writing, background ingestion.
