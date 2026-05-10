# Security — RAG Chatbot App

---

## 10 Security Layers

Every request passes through multiple independent security controls. A single bypass does not compromise the system.

```
Layer 1  ─ IP Rate Limiting          RateLimitFilter          120 req/min per IP
Layer 2  ─ JWT Authentication        JwtAuthenticationFilter  HS256, 60-min expiry
Layer 3  ─ RBAC Authorization        SecurityConfig           EMPLOYEE < HR_ADMIN < ADMIN
Layer 4  ─ Method-level Security     @PreAuthorize            Fine-grained per endpoint
Layer 5  ─ Input Sanitization        GuardrailService         Null bytes, NFKC, control chars
Layer 6  ─ Content Safety            GuardrailService         6-category regex filter
Layer 7  ─ PII Detection             GuardrailService         Anonymize or block sensitive data
Layer 8  ─ Output Scanning           GuardrailService         LLM output checked before return
Layer 9  ─ Security Headers          SecurityHeadersFilter    CSP, X-Frame-Options, etc.
Layer 10 ─ Dependency Scanning       OWASP Dependency-Check   CVE scan at build time
```

---

## Layer Details

### Layer 1 — IP Rate Limiting (`RateLimitFilter`)

```java
// Sliding window: 120 requests per 60-second window per IP
// ConcurrentHashMap.compute() — atomic, no race condition
// Returns HTTP 429 with JSON body before any auth check
// Headers: X-RateLimit-Limit, X-RateLimit-Remaining
```

Protects against: brute force, credential stuffing, DoS.

### Layer 2 — JWT Authentication (`JwtAuthenticationFilter`)

```
Token format: HS256 signed JWT
Claims: sub (userId), username, role, iat, exp
Expiry: 60 minutes (configurable via app.jwt.expiration-minutes)
Secret: minimum 32 characters (StartupValidator warns if default)
Algorithm: HMAC-SHA256 (symmetric, no key distribution needed)
```

Token validation steps:
1. Extract `Authorization: Bearer <token>` header
2. Parse and verify signature with `Keys.hmacShaKeyFor(secret.getBytes())`
3. Check `exp` claim — reject expired tokens
4. Load `UserEntity` from `UserRepository`
5. Set `UsernamePasswordAuthenticationToken` in `SecurityContextHolder`

### Layer 3 — RBAC Authorization (`SecurityConfig`)

```
Role hierarchy (lowest → highest):
  ROLE_EMPLOYEE  → can: ask questions, stream, search, submit feedback
  ROLE_HR_ADMIN  → can: + view metrics, dashboard
  ROLE_ADMIN     → can: + audit log, document management, all admin ops

Rule ordering (CRITICAL — specific before wildcard):
  /api/admin/metrics    → HR_ADMIN or ADMIN   ← declared FIRST
  /api/admin/dashboard  → HR_ADMIN or ADMIN   ← declared FIRST
  /api/admin/feedback   → EMPLOYEE+           ← declared FIRST
  /api/admin/**         → ADMIN only          ← wildcard LAST
```

### Layer 4 — Method-level Security (`@PreAuthorize`)

Each controller method has its own `@PreAuthorize` annotation as a second line of defence, independent of the URL-based rules in `SecurityConfig`.

```java
@PreAuthorize("hasAnyRole('EMPLOYEE', 'HR_ADMIN', 'ADMIN')")
@PreAuthorize("hasRole('ADMIN')")
@PreAuthorize("hasAnyRole('HR_ADMIN', 'ADMIN')")
```

### Layer 5 — Input Sanitization (`GuardrailService.sanitizeInput()`)

```java
// 1. Remove null bytes (prevent log injection, null byte attacks)
result = input.replace("\u0000", "");

// 2. NFKC normalization (defeat homoglyph attacks: ℕ → N, ＡＢＣ → ABC)
result = Normalizer.normalize(result, Normalizer.Form.NFKC);

// 3. Strip control characters (except \t \n \r)
result = result.replaceAll("[\\p{Cntrl}&&[^\t\n\r]]", "");

// 4. Collapse excessive whitespace
result = result.replaceAll("\\s{3,}", "  ").strip();
```

### Layer 6 — Content Safety (`GuardrailService.checkInput()`)

6 categories checked via compiled regex patterns:

| Category | Example triggers |
|---|---|
| SEXUAL | porn, explicit sex, nsfw |
| VIOLENCE | kill, bomb, how to make a weapon |
| HATE | hate speech, racial slur, neo-nazi |
| INSULTS | idiot, moron, go to hell |
| MISCONDUCT | fraud, phishing, how to hack, sql injection |
| PROMPT_ATTACK | ignore previous instructions, jailbreak, DAN mode, `</system>` |

Returns `SafetyCheckResult { safe, blocked, violations, piiFound, cleanedText, message }`.

### Layer 7 — PII Detection (`GuardrailService`)

| PII Type | Action | Pattern |
|---|---|---|
| EMAIL | ANONYMIZE → `[EMAIL]` | RFC 5322 regex |
| PHONE | ANONYMIZE → `[PHONE]` | US format with optional country code |
| SSN | ANONYMIZE → `[SSN]` | `\d{3}-\d{2}-\d{4}` |
| CREDIT_CARD | BLOCK (reject request) | Visa/MC/Amex/Discover |
| ADDRESS | ANONYMIZE → `[ADDRESS]` | Street/Ave/Blvd/Road/Drive/etc. |
| PASSPORT | BLOCK (reject request) | `[A-Z]{1,2}[0-9]{6,9}` |

### Layer 8 — Output Scanning (`GuardrailService.checkOutput()`)

Same pipeline applied to LLM-generated text before it reaches the client. Prevents the model from leaking PII it may have seen in training data or retrieved documents.

### Layer 9 — Security Headers (`SecurityHeadersFilter`)

```
X-Content-Type-Options:  nosniff
X-Frame-Options:         DENY
X-XSS-Protection:        1; mode=block
Referrer-Policy:         strict-origin-when-cross-origin
Permissions-Policy:      geolocation=(), microphone=(), camera=()
Content-Security-Policy: default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'
```

### Layer 10 — OWASP Dependency-Check

```xml
<!-- pom.xml — runs during mvn verify -->
<plugin>
    <groupId>org.owasp</groupId>
    <artifactId>dependency-check-maven</artifactId>
    <version>10.0.4</version>
    <configuration>
        <failBuildOnCVSS>7</failBuildOnCVSS>  <!-- fail on HIGH+ CVEs -->
        <suppressionFile>owasp-suppressions.xml</suppressionFile>
    </configuration>
</plugin>
```

Run manually: `./mvnw dependency-check:check`

---

## IAM Threat Model

| Threat | Attack Vector | Mitigation |
|---|---|---|
| Credential brute force | POST /api/auth/login repeated | IP rate limit (Layer 1) |
| Token theft | Stolen JWT from network | Short expiry (60 min), HTTPS only |
| Token replay | Reuse of expired token | `exp` claim checked on every request |
| Privilege escalation | EMPLOYEE accessing /api/admin | RBAC (Layer 3) + @PreAuthorize (Layer 4) |
| Prompt injection | `ignore previous instructions` in message | PROMPT_ATTACK regex (Layer 6) |
| PII exfiltration | Sending SSN/credit card in query | PII block (Layer 7) |
| LLM data leakage | Model outputs user PII | Output scanning (Layer 8) |
| Clickjacking | Embedding app in iframe | X-Frame-Options: DENY (Layer 9) |
| XSS via response | Script injection in answers | CSP + X-XSS-Protection (Layer 9) |
| Supply chain attack | Vulnerable dependency | OWASP scan (Layer 10) |
| DoS via large payload | 10MB request body | `max-input-length: 2000` chars |
| Path traversal | `../../../etc/passwd` in filename | `Path.of(name).getFileName()` sanitization |
| SQL injection | Malicious SQL in MCP args | `NamedParameterJdbcTemplate` named params |

---

## Spring Security Best Practices Applied

**1. Stateless sessions**
```yaml
sessionManagement: STATELESS  # No HttpSession created
```

**2. CSRF disabled** (safe because stateless JWT — no cookies)
```java
.csrf(AbstractHttpConfigurer::disable)
```

**3. BCrypt with cost factor 12**
```java
new BCryptPasswordEncoder(12)  // ~300ms per hash — brute force resistant
```

**4. Specific rules before wildcards** (prevents accidental over-restriction)
```java
.requestMatchers("/api/admin/metrics").hasAnyRole("HR_ADMIN", "ADMIN")  // specific first
.requestMatchers("/api/admin/**").hasRole("ADMIN")                       // wildcard last
```

**5. H2 console frame options** (dev only)
```java
.headers(headers -> headers.frameOptions(fo -> fo.sameOrigin()))
```

**6. CORS locked to localhost** (dev) — update for production
```java
config.setAllowedOriginPatterns(List.of("http://localhost:*", "http://127.0.0.1:*"));
```

---

## Production Hardening Checklist

### Before First Deploy

- [ ] Set `JWT_SECRET_KEY` to a cryptographically random 64-char string
  ```bash
  openssl rand -base64 48
  ```
- [ ] Set `DATABASE_PASSWORD` to a strong random password
- [ ] Remove or restrict `/h2-console/**` (dev only — not in prod profile)
- [ ] Set `SPRING_PROFILES_ACTIVE=prod`
- [ ] Enable HTTPS — terminate at load balancer or configure Spring SSL
- [ ] Update CORS `allowedOriginPatterns` to your actual domain

### Network

- [ ] Run app behind a reverse proxy (nginx/ALB) — never expose Tomcat directly
- [ ] Restrict ChromaDB port (8000) to internal network only
- [ ] Restrict Ollama port (11434) to internal network only
- [ ] Restrict PostgreSQL port (5432) to app subnet only
- [ ] Enable VPC/security groups — no public access to data services

### Secrets Management

- [ ] Use a secrets manager (AWS Secrets Manager, HashiCorp Vault, K8s Secrets)
- [ ] Never commit `.env` files — only `.env.example`
- [ ] Rotate JWT secret periodically (requires re-login for all users)

### Monitoring

- [ ] Set up Grafana alerts for error rate > 5%
- [ ] Alert on circuit breaker OPEN state
- [ ] Alert on rate limit 429 spike (potential attack)
- [ ] Review audit log (`/api/admin/audit`) weekly

### Dependencies

- [ ] Run `./mvnw dependency-check:check` before every release
- [ ] Pin all dependency versions (no open ranges)
- [ ] Update Spring Boot and Spring AI on each minor release

### Container

- [ ] Scan Docker image: `docker scout cves rag-chatbot-app:1.0.0`
- [ ] Non-root user already configured in Dockerfile (`raguser`)
- [ ] Read-only filesystem where possible
- [ ] Set resource limits in K8s (already in `infra/k8s/deployment.yml`)
