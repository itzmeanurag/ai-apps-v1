# Logging — Structured JSON with Logback

---

## Overview

All logs are structured JSON — every line is a valid JSON object. This makes logs machine-parseable by Elasticsearch, CloudWatch, Datadog, or any log aggregator without custom parsing rules.

The correlation ID threads through every log line for a single request, so you can trace a complete request across all layers with one grep.

---

## Logback Configuration (`logback-spring.xml`)

```xml
<configuration>
  <!-- Console appender — structured JSON -->
  <appender name="CONSOLE" class="ch.qos.logback.core.ConsoleAppender">
    <encoder class="ch.qos.logback.classic.encoder.PatternLayoutEncoder">
      <pattern>
        {"timestamp":"%d{yyyy-MM-dd'T'HH:mm:ss.SSSZ}",
         "level":"%-5level",
         "app":"${appName}",
         "logger":"%logger{36}",
         "thread":"%thread",
         "correlationId":"%X{correlationId:-}",
         "message":"%message"}%n
      </pattern>
    </encoder>
  </appender>

  <!-- Rolling file appender — prod only -->
  <appender name="FILE" class="ch.qos.logback.core.rolling.RollingFileAppender">
    <file>./logs/rag-chatbot.log</file>
    <rollingPolicy class="ch.qos.logback.core.rolling.TimeBasedRollingPolicy">
      <fileNamePattern>./logs/rag-chatbot.%d{yyyy-MM-dd}.%i.log.gz</fileNamePattern>
      <maxFileSize>50MB</maxFileSize>
      <maxHistory>30</maxHistory>
      <totalSizeCap>1GB</totalSizeCap>
    </rollingPolicy>
  </appender>

  <!-- dev profile: DEBUG, console only -->
  <springProfile name="dev">
    <root level="DEBUG"><appender-ref ref="CONSOLE"/></root>
    <logger name="com.rag"                  level="DEBUG"/>
    <logger name="org.springframework.ai"   level="DEBUG"/>
    <logger name="org.springframework.security" level="DEBUG"/>
    <logger name="org.hibernate.SQL"        level="DEBUG"/>
  </springProfile>

  <!-- prod profile: INFO, console + rolling file -->
  <springProfile name="prod">
    <root level="INFO">
      <appender-ref ref="CONSOLE"/>
      <appender-ref ref="FILE"/>
    </root>
    <logger name="com.rag"                  level="INFO"/>
    <logger name="org.springframework.ai"   level="WARN"/>
    <logger name="org.springframework.security" level="WARN"/>
  </springProfile>
</configuration>
```

---

## MDC Fields

MDC (Mapped Diagnostic Context) is a per-thread key-value store that Logback automatically includes in every log line.

| MDC Key | Set By | Value | Example |
|---|---|---|---|
| `correlationId` | `RequestCorrelationFilter` | UUID or client-provided `X-Correlation-Id` | `"a3f2c1d4-..."` |

### How it works

```java
// RequestCorrelationFilter.doFilterInternal()
String correlationId = request.getHeader("X-Correlation-Id");
if (correlationId == null) correlationId = UUID.randomUUID().toString();

MDC.put("correlationId", correlationId);          // ← available to all loggers
request.setAttribute("correlationId", correlationId);
response.setHeader("X-Correlation-Id", correlationId);

try {
    chain.doFilter(request, response);
} finally {
    MDC.remove("correlationId");                   // ← always cleaned up
}
```

### Tracing a request with correlationId

```bash
# Client sends request with a known ID
curl -H "X-Correlation-Id: my-trace-123" \
     -H "Authorization: Bearer $TOKEN" \
     -X POST http://localhost:8080/api/chat/ask \
     -d '{"message": "What is the vacation policy?"}'

# Grep all log lines for that request across all layers
grep '"correlationId":"my-trace-123"' ./logs/rag-chatbot.log
```

Output (one request, multiple log lines, all linked):
```json
{"timestamp":"2026-05-11T10:23:44.123Z","level":"DEBUG","logger":"c.r.c.f.RequestCorrelationFilter","correlationId":"my-trace-123","message":"Assigned correlationId"}
{"timestamp":"2026-05-11T10:23:44.125Z","level":"DEBUG","logger":"c.r.c.f.RateLimitFilter","correlationId":"my-trace-123","message":"IP=127.0.0.1 count=3"}
{"timestamp":"2026-05-11T10:23:44.130Z","level":"INFO","logger":"c.r.c.s.ChatService","correlationId":"my-trace-123","message":"RAG pipeline complete: session=sess-abc docs=5 latency=1234ms"}
{"timestamp":"2026-05-11T10:23:44.132Z","level":"INFO","logger":"c.r.c.f.RequestLoggingInterceptor","correlationId":"my-trace-123","message":"method=POST uri=/api/chat/ask status=200 latency_ms=1234 ip=127.0.0.1"}
```

---

## Log Levels by Component

| Logger | dev | prod | What it logs |
|---|---|---|---|
| `com.rag` (all) | DEBUG | INFO | Application logic |
| `com.rag.chat.service.ChatService` | DEBUG | INFO | RAG pipeline steps, latency |
| `com.rag.guardrail.service.GuardrailService` | DEBUG | INFO | Safety violations, PII found |
| `com.rag.search.service.RetrievalService` | DEBUG | INFO | BM25 index updates, vector search failures |
| `com.rag.mcp.service.McpChatOrchestrator` | DEBUG | INFO | ReAct iterations, tool calls |
| `com.rag.admin.service.AuditService` | DEBUG | INFO | Audit write failures |
| `org.springframework.ai` | DEBUG | WARN | Spring AI internals |
| `org.springframework.security` | DEBUG | WARN | Auth decisions |
| `org.hibernate.SQL` | DEBUG | OFF | SQL statements |

---

## Audit Logger (`AuditService`)

The audit log is separate from the application log. It records every security-relevant event as JSONL (one JSON object per line) in `./data/audit.jsonl`.

### Audit Events

| Event | Trigger | Extras |
|---|---|---|
| `question_asked` | Every `POST /api/chat/ask` | `question` (truncated to 200 chars), `sessionId` |
| `login` | Successful `POST /api/auth/login` | `success: true` |
| `login_failed` | Failed login attempt | `success: false` |

### Audit Entry Format

```json
{
  "id": "550e8400-e29b-41d4-a716-446655440000",
  "timestamp": "2026-05-11T10:23:44.123Z",
  "event": "question_asked",
  "userId": "employee1",
  "role": "ROLE_EMPLOYEE",
  "extras": {
    "question": "What is the vacation policy?",
    "sessionId": "sess-employee1-a3f2c1d4"
  }
}
```

### Thread Safety

`AuditService` uses a `ReentrantLock` to serialize all writes:

```java
private final ReentrantLock writeLock = new ReentrantLock();

private void writeEntry(AuditLogEntity entry) {
    writeLock.lock();
    try {
        // append to JSONL file
    } finally {
        writeLock.unlock();  // always released
    }
}
```

All public methods are `@Async("ragTaskExecutor")` — audit writes never block the request thread.

### Querying the Audit Log

```bash
# Via API (last 100 entries)
curl -H "Authorization: Bearer $ADMIN_TOKEN" \
  http://localhost:8080/api/admin/audit?limit=100

# Direct file query — all failed logins today
grep '"event":"login_failed"' ./data/audit.jsonl | \
  grep "2026-05-11"

# Count questions per user
grep '"event":"question_asked"' ./data/audit.jsonl | \
  jq -r '.userId' | sort | uniq -c | sort -rn
```

---

## Runtime Log Level Changes

Change log levels without restarting the application via Spring Boot Actuator.

```bash
# View current levels
curl http://localhost:8080/actuator/loggers/com.rag

# Enable DEBUG for guardrail in production (temporary)
curl -X POST http://localhost:8080/actuator/loggers/com.rag.guardrail \
  -H "Content-Type: application/json" \
  -d '{"configuredLevel": "DEBUG"}'

# Restore to INFO
curl -X POST http://localhost:8080/actuator/loggers/com.rag.guardrail \
  -H "Content-Type: application/json" \
  -d '{"configuredLevel": "INFO"}'

# Enable SQL logging temporarily
curl -X POST http://localhost:8080/actuator/loggers/org.hibernate.SQL \
  -H "Content-Type: application/json" \
  -d '{"configuredLevel": "DEBUG"}'
```

---

## Log Aggregation Setup

### ELK Stack (Elasticsearch + Logstash + Kibana)

Since logs are already structured JSON, Logstash needs minimal config:

```ruby
# logstash.conf
input {
  file {
    path => "/app/logs/rag-chatbot.log"
    codec => "json"
  }
}
output {
  elasticsearch {
    hosts => ["elasticsearch:9200"]
    index => "rag-chatbot-%{+YYYY.MM.dd}"
  }
}
```

### CloudWatch (AWS)

```bash
# Install CloudWatch agent, point to log file
# The JSON format is auto-parsed by CloudWatch Logs Insights

# Example query:
fields @timestamp, level, correlationId, message
| filter level = "ERROR"
| sort @timestamp desc
| limit 50
```

### Datadog

```yaml
# datadog-agent.yaml
logs:
  - type: file
    path: /app/logs/rag-chatbot.log
    service: rag-chatbot-app
    source: java
    sourcecategory: sourcecode
```
