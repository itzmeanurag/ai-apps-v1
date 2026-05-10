<div align="center">

# ☕ AI Apps — Java Engineering Lab

### *Turning complexity into code, one breakthrough at a time.*

[![Java](https://img.shields.io/badge/Java-21%2B-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)](https://openjdk.org)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.3-6DB33F?style=for-the-badge&logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![Spring AI](https://img.shields.io/badge/Spring%20AI-1.0-6DB33F?style=for-the-badge&logo=spring&logoColor=white)](https://spring.io/projects/spring-ai)
[![Ollama](https://img.shields.io/badge/Ollama-Local%20LLM-black?style=for-the-badge&logo=ollama&logoColor=white)](https://ollama.ai)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow?style=for-the-badge)](LICENSE)

---

**A production-grade AI engineering repository** — built for Java developers who want to go beyond tutorials and actually ship autonomous, high-scale AI systems.

Every application in this repo is fully documented, tested, and deployable.

</div>

---

## 👤 About the Author

```
Engineering AI  |  Architecting Clouds  |  Coding Full-Stack Systems
Built for: Delta  |  JPMC  |  GE  |  Elevance Health  |  Fidelity
```

With **more than a decade of mastery** in the technology sector, I don't just build architectures — I engineer digital ecosystems. My career has been defined by delivering robust, scalable solutions for industry titans across aviation, finance, healthcare, and industrial sectors.

| Company | Domain | What I Built |
|---|---|---|
| ✈️ **Delta Air Lines** | Aviation | High-scale reservation, operations, and real-time data systems |
| 🏦 **JPMorgan Chase & Co.** | Finance | High-stakes financial infrastructure, risk platforms, trading systems |
| ⚙️ **General Electric (GE)** | Industrial | Industrial-grade digital ecosystems, IoT data pipelines |
| 🏥 **Elevance Health** | Healthcare | Mission-critical healthcare infrastructure, claims processing |
| 📈 **Fidelity Investments** | Fintech | Large-scale investment platforms, portfolio analytics |

> **Corporate architect by day, digital revolutionist by night.**
> If you're ready to break free from the guesswork and actually start building autonomous, high-scale systems — you're in the right place.
>
> *Let's build something legendary together.*

---

## 🗺️ What This Repository Covers

This is not a collection of toy demos. Every project here is engineered with **production patterns** — security, observability, scalability, and maintainability baked in from day one.

### 🔬 AI Application Tracks

```
ai-apps/
│
├── 📦 RAG Applications          ← Retrieval-Augmented Generation
│   └── rag-chatbot-app          ← ✅ LIVE — Full production RAG chatbot
│
├── 🖼️  Multimodal Applications   ← Vision + Language + Audio (coming soon)
│   ├── image-qa-app             ← Visual question answering
│   ├── doc-intelligence-app     ← PDF/image document understanding
│   └── audio-transcribe-app     ← Speech-to-text + summarization
│
├── 🤖 Autonomous Agents         ← Tool-using, self-directing AI (coming soon)
│   ├── research-agent           ← Web search + synthesis agent
│   ├── code-review-agent        ← Automated PR review agent
│   └── data-analyst-agent       ← SQL + chart generation agent
│
├── 🔧 Fine-Tuning Lab           ← Domain adaptation & model customization (coming soon)
│   ├── lora-finetune            ← Fine-tune models via Spring AI adapters
│   └── feedback-loop            ← Human feedback → training data pipeline
│
└── 🏗️  Production Patterns       ← Enterprise AI infrastructure (coming soon)
    ├── llm-gateway              ← Multi-model routing, caching, rate limiting
    ├── vector-db-benchmark      ← PGVector vs Redis vs Chroma comparison
    └── ai-observability         ← Tracing, evaluation, drift detection
```

---

## 🚀 Application 01 — `rag-chatbot-app`

> **Status: ✅ Complete & Production-Ready**

The first application in this repo is a **full-stack, production-grade RAG (Retrieval-Augmented Generation) chatbot** built entirely in Java with Spring Boot and Spring AI — the kind of system that powers enterprise knowledge bases, HR assistants, and internal documentation search at scale.

### What It Does

Instead of relying on an LLM's training data (which may be outdated or wrong), this chatbot **retrieves answers directly from your documents** — grounded, cited, and verifiable.

```
Your Question
│
▼
┌─────────────────────────────────────────────────────────┐
│  GUARDRAILS  →  HYBRID SEARCH  →  LLM GENERATION        │
│  (safety +      (keyword +        (Mistral 7B via        │
│   PII check)     vector + RRF +    Ollama, local)        │
│                  re-ranking)                             │
└─────────────────────────────────────────────────────────┘
│
▼
Grounded Answer + Source Citations + Quality Score
```

### Tech Stack

| Layer | Technology | Why |
|---|---|---|
| **LLM** | Mistral 7B via Ollama | Local, private, no API costs |
| **Embeddings** | nomic-embed-text | 768-dim, fast, accurate |
| **Vector Store** | PGVector / SimpleVectorStore | Spring AI native, production-upgradeable |
| **Retrieval** | Keyword + Vector + RRF + Re-ranking | +25–35% accuracy over vector-only |
| **Orchestration** | Spring AI 1.0 | First-class Spring integration, advisors API |
| **API** | Spring Web (REST) + Spring Security + JWT | Production-ready, OpenAPI/Swagger docs |
| **UI** | Thymeleaf / REST client | Clean web interface, zero extra framework |
| **Memory** | Spring AI ChatMemory (in-memory + JDBC) | Persistent across restarts |
| **Safety** | Custom guardrail advisors + PII detection | Enterprise-grade content filtering |
| **Observability** | Spring Actuator + Micrometer + Zipkin | Metrics, tracing, health endpoints |

### Key Features

- **🔍 Hybrid Search** — Keyword matching + semantic vector search, merged with Reciprocal Rank Fusion, re-ranked for precision
- **🧠 Conversation Memory** — Spring AI `ChatMemory` advisor with JDBC persistence — survives restarts
- **🛡️ Enterprise Guardrails** — Custom Spring AI advisors for content safety, PII detection (email/phone/SSN/credit card), and prompt injection defence
- **🔐 Production Auth** — Spring Security + JWT tokens + BCrypt passwords + role-based access (employee / hr_admin / admin)
- **📊 Full Observability** — Spring Actuator health/metrics, Micrometer counters, audit logging, quality scoring
- **🌊 Streaming** — Server-Sent Events (SSE) token-by-token output for instant perceived response
- **🎓 18-Lesson Curriculum** — Every concept taught step-by-step in `lessons/`
- **🔧 Document Ingestion Pipeline** — ETL readers for PDF, Word, text — chunked and embedded automatically

### Project Structure

```
rag-chatbot-app/
├── src/main/java/com/aiapps/rag/
│   ├── RagChatbotApplication.java      # Spring Boot entry point
│   │
│   ├── config/
│   │   ├── AiConfig.java               # Spring AI ChatClient, VectorStore, EmbeddingModel beans
│   │   ├── SecurityConfig.java         # Spring Security + JWT filter chain
│   │   └── AppProperties.java          # @ConfigurationProperties dot-access
│   │
│   ├── chatbot/
│   │   ├── RagChatbot.java             # Core: ingest, retrieve, generate, evaluate
│   │   └── RagAdvisor.java             # Custom Spring AI advisor — retrieval injection
│   │
│   ├── api/
│   │   ├── ChatController.java         # POST /api/chat, GET /api/stream (SSE)
│   │   ├── IngestController.java       # POST /api/ingest — document upload
│   │   ├── MetricsController.java      # GET /api/metrics, /api/audit
│   │   └── AuthController.java         # POST /api/auth/login, /api/auth/refresh
│   │
│   ├── auth/
│   │   ├── JwtService.java             # JWT generation + validation
│   │   ├── UserDetailsServiceImpl.java # Spring Security user loading
│   │   └── JwtAuthFilter.java          # OncePerRequestFilter JWT interceptor
│   │
│   ├── guardrails/
│   │   ├── ContentSafetyAdvisor.java   # Spring AI RequestResponseAdvisor — 6 categories
│   │   ├── PiiDetectionAdvisor.java    # PII detection + anonymization advisor
│   │   └── ModelGovernanceService.java # SHA-256 checksums, supply chain safety
│   │
│   ├── retrieval/
│   │   ├── HybridRetriever.java        # BM25 + VectorStore + RRF fusion
│   │   ├── ReRankingService.java       # Cross-encoder style re-ranking
│   │   └── DocumentIngestionService.java # ETL: load → split → embed → store
│   │
│   ├── memory/
│   │   └── MemoryConfig.java           # ChatMemory bean (in-memory + JDBC profiles)
│   │
│   ├── evaluation/
│   │   ├── RagQualityMonitor.java      # Relevance + groundedness scoring
│   │   ├── FeedbackService.java        # User ratings → training data
│   │   └── SemanticCacheService.java   # Embedding similarity cache
│   │
│   ├── audit/
│   │   └── AuditService.java           # Thread-safe structured audit logging
│   │
│   └── model/
│       ├── ChatRequest.java            # Request DTOs
│       ├── ChatResponse.java           # Response DTOs
│       └── AuditEntry.java             # Audit log record
│
├── src/main/resources/
│   ├── application.yml                 # All settings — models, thresholds, ports
│   ├── application-local.yml.example   # Local overrides template
│   └── prompts/
│       ├── rag-system.st               # StringTemplate — RAG system prompt
│       ├── rag-user.st                 # StringTemplate — user query template
│       └── evaluation.st              # LLM-as-judge evaluation prompt
│
├── src/main/resources/static/          # Thymeleaf web UI assets
├── src/test/                           # Unit + integration tests
├── lessons/                            # 18 standalone teaching examples
├── docs/                               # Architecture + API documentation
├── docker-compose.yml                  # Ollama + PGVector + app stack
└── pom.xml                             # Maven — Spring AI BOM managed
```

### Quick Start

```bash
# 1. Pull AI models (one-time)
ollama pull mistral
ollama pull nomic-embed-text

# 2. Clone and build
git clone <repo-url>
cd rag-chatbot-app
./mvnw clean package -DskipTests

# 3. Configure
cp src/main/resources/application-local.yml.example \
   src/main/resources/application-local.yml
# → set jwt.secret and any model overrides

# 4. Start dependencies (PGVector via Docker)
docker-compose up -d pgvector

# 5. Run the application
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
# → http://localhost:8080

# 6. Ingest sample documents
curl -X POST http://localhost:8080/api/ingest \
  -H "Authorization: Bearer <token>" \
  -F "file=@data/documents/company-policy.pdf"

# 7. Ask a question
curl -X POST http://localhost:8080/api/chat \
  -H "Authorization: Bearer <token>" \
  -H "Content-Type: application/json" \
  -d '{"message": "What is the vacation policy?"}'

# 8. Stream a response (SSE)
curl -N http://localhost:8080/api/stream \
  -H "Authorization: Bearer <token>" \
  -H "Content-Type: application/json" \
  -d '{"message": "Summarize the technical guide"}'
```

### Default API Users

| Username | Password | Role | Access |
|---|---|---|---|
| `admin` | `admin123` | admin | Everything |
| `hr_manager` | `hr123` | hr_admin | Metrics + dashboard |
| `employee1` | `emp123` | employee | Ask questions |

### 18-Lesson Learning Path

| # | File | Concept |
|---|---|---|
| 01 | `01_BasicChat.java` | Spring AI `ChatClient` — prompt → response |
| 02 | `02_Embeddings.java` | Text → vectors, cosine similarity with `EmbeddingModel` |
| 03 | `03_IngestDocuments.java` | `DocumentReader` + `TextSplitter` + `VectorStore` |
| 04 | `04_RagChatbot.java` | Full retrieval + generation with `QuestionAnswerAdvisor` |
| 05 | `05_Evaluation.java` | LLM-as-judge: relevance + groundedness scoring |
| 06 | `06_StructuredOutput.java` | `BeanOutputConverter` — JSON → Java POJOs |
| 07 | `07_ChatMemory.java` | `MessageChatMemoryAdvisor` — persistent conversation |
| 08 | `08_PromptTemplates.java` | `PromptTemplate` + StringTemplate `.st` files |
| 09 | `09_Guardrails.java` | Custom `RequestResponseAdvisor` — content safety |
| 10 | `10_PiiDetection.java` | PII detection + anonymization advisor |
| 11 | `11_InputSanitization.java` | Injection defence, input validation patterns |
| 12 | `12_HybridSearch.java` | Keyword + vector + RRF + re-ranking |
| 13 | `13_Streaming.java` | `Flux<String>` SSE token-by-token streaming |
| 14 | `14_FunctionCalling.java` | Spring AI `@Tool` — LLM-driven function execution |
| 15 | `15_HumanFeedback.java` | Ratings → structured training data |
| 16 | `16_RagMonitoring.java` | Quality monitor + semantic cache |
| 17 | `17_ApiAndAuth.java` | Spring Security + JWT + RBAC patterns |
| 18 | `18_Configuration.java` | `@ConfigurationProperties` dot-access system |

---

## 🔬 AI Research Coverage

This repository is grounded in current AI research. Here's what each application area covers and the papers/techniques behind it:

### Retrieval-Augmented Generation (RAG)

| Technique | Paper / Source | Implemented In |
|---|---|---|
| RAG baseline | *Lewis et al., 2020 — "Retrieval-Augmented Generation for Knowledge-Intensive NLP Tasks"* | `rag-chatbot-app` |
| BM25 ranking | *Robertson & Zaragoza, 2009 — "The Probabilistic Relevance Framework: BM25 and Beyond"* | `retrieval/HybridRetriever.java` |
| Reciprocal Rank Fusion | *Cormack et al., 2009 — "Reciprocal Rank Fusion outperforms Condorcet and individual Rank Learning Methods"* | `retrieval/HybridRetriever.java` |
| Cross-encoder re-ranking | *Nogueira & Cho, 2019 — "Passage Re-ranking with BERT"* | `retrieval/ReRankingService.java` |
| HyDE (Hypothetical Document Embeddings) | *Gao et al., 2022 — "Precise Zero-Shot Dense Retrieval without Relevance Labels"* | `prompts/rag-user.st` |
| LLM-as-judge evaluation | *Zheng et al., 2023 — "Judging LLM-as-a-Judge with MT-Bench"* | `evaluation/RagQualityMonitor.java` |
| Semantic caching | Industry pattern — embedding similarity for cache lookup | `evaluation/SemanticCacheService.java` |

### Spring AI Patterns

| Technique | Spring AI Feature | Implemented In |
|---|---|---|
| Advisor chain | `RequestResponseAdvisor` | `guardrails/`, `chatbot/RagAdvisor.java` |
| Retrieval augmentation | `QuestionAnswerAdvisor` | `chatbot/RagChatbot.java` |
| Conversation memory | `MessageChatMemoryAdvisor` | `memory/MemoryConfig.java` |
| Structured output | `BeanOutputConverter` | `evaluation/RagQualityMonitor.java` |
| Function calling | `@Tool` / `FunctionCallback` | `lessons/14_FunctionCalling.java` |
| Streaming | `ChatClient.stream()` → `Flux<String>` | `api/ChatController.java` |
| Document ETL | `DocumentReader`, `TextSplitter`, `VectorStore` | `retrieval/DocumentIngestionService.java` |

### Safety & Alignment

| Technique | Paper / Source | Implemented In |
|---|---|---|
| Prompt injection defence | *Perez & Ribeiro, 2022 — "Ignore Previous Prompt"* | `guardrails/ContentSafetyAdvisor.java` |
| PII detection & anonymization | GDPR / HIPAA compliance patterns | `guardrails/PiiDetectionAdvisor.java` |
| Model governance | NIST AI RMF, EU AI Act patterns | `guardrails/ModelGovernanceService.java` |
| Graceful degradation | Production reliability engineering | `evaluation/RagQualityMonitor.java` |

---

## 🗓️ Roadmap

| Quarter | Application | Description |
|---|---|---|
| ✅ Q1 2025 | `rag-chatbot-app` | Production RAG chatbot — complete |
| 🔜 Q2 2025 | `multimodal-app` | Vision + language: image Q&A, PDF intelligence |
| 🔜 Q2 2025 | `research-agent` | Autonomous web research agent with Spring AI tool calling |
| 🔜 Q3 2025 | `llm-gateway` | Multi-model routing, semantic caching, cost tracking |
| 🔜 Q3 2025 | `code-review-agent` | Automated PR review with security scanning |
| 🔜 Q4 2025 | `data-analyst-agent` | Natural language → SQL → charts pipeline |
| 🔜 Q4 2025 | `ai-observability` | LLM tracing, evaluation drift, production monitoring |

---

## 🏗️ Engineering Philosophy

Every application in this repo is built on five non-negotiable principles:

```
1. PRODUCTION-FIRST     No toy demos. Every pattern is deployable.
2. SECURITY BY DEFAULT  Auth, guardrails, audit logging from day one.
3. OBSERVABLE           Metrics, tracing, and quality scoring built in.
4. TEACHABLE            Every concept explained with comments and lessons.
5. UPGRADEABLE          Local → cloud swap requires changing 2-3 lines.
```

---

## 📋 Prerequisites

```bash
# Required
Java 21+
Maven 3.9+ (or use the included ./mvnw wrapper)
Ollama  (https://ollama.ai)
Docker  (for PGVector and optional full stack)

# Pull models
ollama pull mistral            # 4GB — generation
ollama pull nomic-embed-text   # 274MB — embeddings

# Optional
Docker Desktop (for docker-compose full stack)
```

### Key Dependencies (managed via Spring AI BOM)

```xml
<dependencyManagement>
  <dependencies>
    <dependency>
      <groupId>org.springframework.ai</groupId>
      <artifactId>spring-ai-bom</artifactId>
      <version>1.0.0</version>
      <type>pom</type>
      <scope>import</scope>
    </dependency>
  </dependencies>
</dependencyManagement>
```

---

## 📄 License

MIT — see [LICENSE](LICENSE)

---

<div align="center">

**Built with precision. Engineered for scale. Documented for humans.**

*If this repo helps you ship something great — star it, fork it, build on it.*

</div>
