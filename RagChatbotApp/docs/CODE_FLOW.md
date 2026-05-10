# Code Flow — RAG Chatbot App

---

## Module Structure Diagram

```
┌─────────────────────────────────────────────────────────────────────┐
│                         HTTP Request                                │
└──────────────────────────────┬──────────────────────────────────────┘
                               │
              ┌────────────────▼────────────────┐
              │         common/filter/           │
              │  RequestCorrelationFilter (1)    │  ← assigns X-Correlation-Id
              │  SecurityHeadersFilter    (2)    │  ← CSP, X-Frame-Options
              │  RateLimitFilter          (3)    │  ← 120 req/min per IP
              │  JwtAuthenticationFilter  (4)    │  ← validates Bearer token
              └────────────────┬────────────────┘
                               │
              ┌────────────────▼────────────────┐
              │      Spring Security Filter      │
              │      (SecurityConfig rules)      │  ← RBAC authorization
              └────────────────┬────────────────┘
                               │
         ┌─────────────────────┼──────────────────────┐
         │                     │                      │
    ┌────▼────┐          ┌─────▼─────┐         ┌─────▼─────┐
    │  auth/  │          │   chat/   │         │   mcp/    │
    │ Auth    │          │  Chat     │         │  McpServer│
    │ Controller         │  Controller         │  Controller
    └────┬────┘          └─────┬─────┘         └─────┬─────┘
         │                     │                      │
    ┌────▼────┐          ┌─────▼─────┐         ┌─────▼─────┐
    │AuthSvc  │          │ ChatSvc   │         │McpChat    │
    │JwtSvc   │          │ MemorySvc │         │Orchestrator
    └─────────┘          └─────┬─────┘         └─────┬─────┘
                               │                      │
                    ┌──────────┼──────────┐    ┌──────▼──────┐
                    │          │          │    │McpTool      │
              ┌─────▼──┐ ┌────▼───┐ ┌───▼──┐ │Executor     │
              │guardrail│ │search/ │ │admin/│ └──────┬──────┘
              │GuardSvc │ │Retrieval│ │Audit │        │
              └─────────┘ │EvalSvc │ │Metrics        │
                          └────┬───┘ └──────┘  ┌─────▼──────┐
                               │               │McpDatabase │
                          ┌────▼────┐          │Service     │
                          │ChromaDB │          │(JdbcTemplate)
                          │VectorStore         └────────────┘
                          └─────────┘
```

---

## Full POST /api/chat/ask Request Flow

Every step maps to a real class and method in the codebase.

### Step 1 — Filter Chain (common/filter/)

```
HTTP POST /api/chat/ask
  │
  ├─ RequestCorrelationFilter.doFilterInternal()
  │    • Reads X-Correlation-Id header (or generates UUID)
  │    • Puts correlationId into MDC → appears in every log line
  │    • Sets X-Correlation-Id response header
  │
  ├─ SecurityHeadersFilter.doFilterInternal()
  │    • Adds: X-Content-Type-Options, X-Frame-Options, CSP, etc.
  │
  ├─ RateLimitFilter.doFilterInternal()
  │    • Extracts client IP (X-Forwarded-For or remoteAddr)
  │    • Checks sliding window counter (ConcurrentHashMap)
  │    • If > 120 req/min → returns HTTP 429 immediately
  │    • Sets X-RateLimit-Limit and X-RateLimit-Remaining headers
  │
  └─ JwtAuthenticationFilter.doFilterInternal()
       • Reads Authorization: Bearer <token>
       • Calls JwtService.extractUsername(token)
       • Loads UserEntity via UserDetailsServiceImpl
       • Calls JwtService.isTokenValid(token, userDetails)
       • Sets UsernamePasswordAuthenticationToken in SecurityContext
```

### Step 2 — Spring Security Authorization (common/config/SecurityConfig)

```
SecurityFilterChain.authorizeHttpRequests()
  • /api/chat/ask → requires ROLE_EMPLOYEE, ROLE_HR_ADMIN, or ROLE_ADMIN
  • If not authenticated → HTTP 401
  • If wrong role → HTTP 403
```

### Step 3 — Controller (chat/controller/ChatController)

```java
@PostMapping("/ask")
@PreAuthorize("hasAnyRole('EMPLOYEE', 'HR_ADMIN', 'ADMIN')")
public ResponseEntity<ChatResponse> ask(
        @Valid @RequestBody QuestionRequest request,
        @AuthenticationPrincipal UserDetails user) {
    return ResponseEntity.ok(chatService.ask(request, user.getUsername()));
}
```

- `@Valid` triggers Bean Validation on `QuestionRequest` (message not blank, max 2000 chars)
- `@AuthenticationPrincipal` injects the authenticated user from SecurityContext

### Step 4 — ChatService.ask() — The RAG Pipeline

```
ChatService.ask(request, userId)
  │
  ├─ 1. SANITIZE
  │    GuardrailService.sanitizeInput(message)
  │    • Removes null bytes (\u0000)
  │    • NFKC Unicode normalization (homoglyph defence)
  │    • Strips control characters
  │    • Collapses excessive whitespace
  │
  ├─ 2. INPUT GUARDRAIL
  │    GuardrailService.checkInput(sanitized)
  │    • Checks 6 safety categories via regex:
  │      SEXUAL, VIOLENCE, HATE, INSULTS, MISCONDUCT, PROMPT_ATTACK
  │    • Detects PII: EMAIL, PHONE, SSN, CREDIT_CARD, ADDRESS, PASSPORT
  │    • Anonymizes PII (replaces with [TYPE] placeholders)
  │    • BLOCKS if violations found → returns HTTP 200 with blocked=true
  │
  ├─ 3. HYBRID RETRIEVAL
  │    RetrievalService.search(effectiveQuery)
  │    │
  │    ├─ BM25 keyword search (in-memory index)
  │    │    • Okapi BM25 (k1=1.5, b=0.75)
  │    │    • Returns top-5 by BM25 score
  │    │
  │    ├─ Vector semantic search (ChromaDB)
  │    │    • VectorStore.similaritySearch(SearchRequest)
  │    │    • nomic-embed-text embeddings (768-dim)
  │    │    • Returns top-5 by cosine similarity
  │    │
  │    └─ Reciprocal Rank Fusion (RRF, k=60)
  │         • Merges both lists: score = Σ 1/(60 + rank)
  │         • Returns unified top-5 ranked list
  │
  ├─ 4. MEMORY CONTEXT
  │    MemoryService.getContext(sessionId)
  │    • Layer 1 — Buffer: last 6 exchanges (full text)
  │    • Layer 2 — Summary: LLM-compressed older exchanges
  │    • Layer 3 — Facts: extracted key facts list
  │    • Returns map: {history, summary, facts, totalExchanges}
  │
  ├─ 5. PROMPT ASSEMBLY
  │    Builds userPrompt string:
  │    • Context documents (retrieved chunks, separated by ---)
  │    • Memory section (history + summary + facts)
  │    • User question
  │
  ├─ 6. LLM GENERATION  ← @CircuitBreaker(name="ollama")
  │    ChatClient.prompt().system(...).user(userPrompt).call().content()
  │    • Spring AI ChatClient → Ollama HTTP API → Mistral 7B
  │    • If Ollama is down: circuit breaker opens → fallbackAsk() called
  │    • @Retry(name="ollama"): 3 attempts, 1s wait on IOException
  │
  ├─ 7. OUTPUT GUARDRAIL
  │    GuardrailService.checkOutput(answer)
  │    • Same 6-category check on LLM output
  │    • PII scan on generated text
  │    • If unsafe: replaces with anonymized version
  │
  ├─ 8. EVALUATION (LLM-as-judge)
  │    EvaluationService.evaluate(question, answer, context)
  │    • Sends eval prompt to LLM: score relevance + groundedness (0–1)
  │    • Parses JSON response: {"relevance": 0.9, "groundedness": 0.85}
  │    • If overall < 0.5: replaces answer with graceful degradation message
  │
  └─ 9. MEMORY UPDATE + RESPONSE
       MemoryService.addExchange(sessionId, question, answer)
       • Appends to buffer layer
       • If buffer > 6: compresses oldest 4 into summary via LLM
       • Extracts key facts from compressed exchanges
       • Persists session as JSON file in ./data/sessions/
       
       Returns ChatResponse {answer, sessionId, sources, quality, latencyMs}
```

### Step 5 — Async Side Effects

```
After response is returned to client:
  │
  ├─ AuditService.logQuestion() [@Async("ragTaskExecutor")]
  │    • Writes JSONL entry to ./data/audit.jsonl
  │    • Thread: rag-async-1 (not the request thread)
  │
  └─ MetricsService.recordRequest()
       • Increments AtomicInteger counters
       • Records Micrometer timer
```

### Step 6 — Response Filters

```
Response travels back through filter chain:
  • RequestLoggingInterceptor.afterCompletion()
      logs: method=POST uri=/api/chat/ask status=200 latency_ms=1234
  • X-Correlation-Id header already set in step 1
  • MDC.remove(correlationId) — cleanup
```

---

## Module Dependencies

```
common/     ← no dependencies on other modules (foundation layer)
auth/       ← depends on: common/
guardrail/  ← depends on: common/
search/     ← depends on: common/
document/   ← depends on: common/, search/
chat/       ← depends on: common/, guardrail/, search/, admin/
mcp/        ← depends on: common/  (standalone, uses JdbcTemplate directly)
admin/      ← depends on: common/
```

Dependency rule: **no circular dependencies**. `chat/` is the highest-level consumer.

---

## How to Add a New Module

Follow this exact pattern — every existing module uses it.

### 1. Create the package structure

```
src/main/java/com/rag/mymodule/
├── controller/MyModuleController.java
├── service/MyModuleService.java
├── dto/MyRequest.java
├── dto/MyResponse.java
├── entity/MyEntity.java          (if needed)
└── repository/MyRepository.java  (if needed)
```

### 2. Controller template

```java
package com.rag.mymodule.controller;

import com.rag.mymodule.dto.MyRequest;
import com.rag.mymodule.dto.MyResponse;
import com.rag.mymodule.service.MyModuleService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/mymodule")
@RequiredArgsConstructor
public class MyModuleController {

    private final MyModuleService myModuleService;

    @PostMapping
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'HR_ADMIN', 'ADMIN')")
    public ResponseEntity<MyResponse> handle(@Valid @RequestBody MyRequest request) {
        return ResponseEntity.ok(myModuleService.process(request));
    }
}
```

### 3. Service template

```java
package com.rag.mymodule.service;

import com.rag.mymodule.dto.MyRequest;
import com.rag.mymodule.dto.MyResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class MyModuleService {

    public MyResponse process(MyRequest request) {
        log.info("Processing: {}", request);
        // implementation
        return MyResponse.builder().build();
    }
}
```

### 4. Add security rule in SecurityConfig

```java
// In SecurityConfig.securityFilterChain():
.requestMatchers("/api/mymodule/**").hasAnyRole("EMPLOYEE", "HR_ADMIN", "ADMIN")
```

### 5. No registration needed

Spring Boot's `@ComponentScan` picks up all `@RestController`, `@Service`, `@Repository` beans automatically because they are under `com.rag.*`.
