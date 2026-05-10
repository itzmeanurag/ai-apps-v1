# Lesson Plan — 18 Lessons: Python to Java/Spring AI

Each lesson maps a Python/LangChain concept directly to its Java/Spring AI equivalent with working code examples from this codebase.

---

## Lesson 01 — Basic Chat: LangChain Chain → Spring AI ChatClient

**Python (LangChain):**
```python
from langchain_ollama import ChatOllama
from langchain_core.prompts import ChatPromptTemplate

llm = ChatOllama(model="mistral")
prompt = ChatPromptTemplate.from_messages([
    ("system", "You are a helpful assistant."),
    ("human", "{question}")
])
chain = prompt | llm
response = chain.invoke({"question": "What is RAG?"})
print(response.content)
```

**Java (Spring AI):**
```java
// AiConfig.java — bean definition
@Bean
public ChatClient chatClient(ChatModel chatModel) {
    return ChatClient.builder(chatModel)
            .defaultSystem("You are a helpful assistant.")
            .build();
}

// Usage in any service
@Service
@RequiredArgsConstructor
public class MyService {
    private final ChatClient chatClient;

    public String ask(String question) {
        return chatClient.prompt()
                .user(question)
                .call()
                .content();
    }
}
```

**Key difference:** Spring AI's `ChatClient` is a fluent builder. No explicit chain composition — the builder handles prompt assembly.

---

## Lesson 02 — Embeddings: OllamaEmbeddings → EmbeddingModel

**Python:**
```python
from langchain_ollama import OllamaEmbeddings
embeddings = OllamaEmbeddings(model="nomic-embed-text")
vector = embeddings.embed_query("What is the vacation policy?")
print(len(vector))  # 768
```

**Java:**
```java
// Spring AI auto-configures EmbeddingModel from application.yml
// spring.ai.ollama.embedding.model: nomic-embed-text

@Service
@RequiredArgsConstructor
public class EmbeddingExample {
    private final EmbeddingModel embeddingModel;

    public float[] embed(String text) {
        return embeddingModel.embed(text);
    }

    public double cosineSimilarity(float[] a, float[] b) {
        double dot = 0, normA = 0, normB = 0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            normA += a[i] * a[i];
            normB += b[i] * b[i];
        }
        return dot / (Math.sqrt(normA) * Math.sqrt(normB));
    }
}
```

---

## Lesson 03 — Document Ingestion: DirectoryLoader → TextReader + TokenTextSplitter

**Python:**
```python
from langchain_community.document_loaders import DirectoryLoader, TextLoader
from langchain.text_splitter import RecursiveCharacterTextSplitter

loader = DirectoryLoader("./data/documents", glob="**/*.txt", loader_cls=TextLoader)
docs = loader.load()
splitter = RecursiveCharacterTextSplitter(chunk_size=512, chunk_overlap=64)
chunks = splitter.split_documents(docs)
```

**Java (from `IngestionService.java`):**
```java
// Load
TextReader reader = new TextReader(new FileSystemResource(path));
List<Document> rawDocs = reader.get();

// Split — Spring AI 1.0 TokenTextSplitter
// Args: defaultChunkSize, minChunkSizeChars, minChunkLengthToEmbed, maxNumChunks, keepSeparator
TokenTextSplitter splitter = new TokenTextSplitter(512, 50, 5, 10000, true);
List<Document> chunks = splitter.apply(rawDocs);

// Enrich metadata
for (int i = 0; i < chunks.size(); i++) {
    chunks.get(i).getMetadata().put("source", filename);
    chunks.get(i).getMetadata().put("chunkIndex", i);
}

// Store in ChromaDB
vectorStore.add(chunks);
```

**Key difference:** Spring AI uses `Document.getContent()` not `getText()`. The `TokenTextSplitter` constructor args differ from LangChain's `RecursiveCharacterTextSplitter`.

---

## Lesson 04 — RAG Pipeline: LangChain RetrievalQA → Spring AI ChatClient + VectorStore

**Python:**
```python
from langchain.chains import RetrievalQA
qa_chain = RetrievalQA.from_chain_type(
    llm=llm,
    retriever=vectorstore.as_retriever(search_kwargs={"k": 5})
)
result = qa_chain.invoke({"query": "What is the sick leave policy?"})
```

**Java (from `ChatService.java`):**
```java
// 1. Retrieve
List<Document> docs = vectorStore.similaritySearch(
    SearchRequest.builder().query(question).topK(5).build()
);

// 2. Build context
String context = docs.stream()
    .map(Document::getContent)
    .collect(Collectors.joining("\n\n---\n\n"));

// 3. Generate with context
String answer = chatClient.prompt()
    .system("Answer based ONLY on the provided context.")
    .user("Context:\n" + context + "\n\nQuestion: " + question)
    .call()
    .content();
```

**Key difference:** Spring AI has no `RetrievalQA` chain. You manually retrieve, build the prompt, and call the LLM. This gives you full control over the prompt format.

---

## Lesson 05 — Evaluation: LLM-as-Judge

**Python:**
```python
eval_prompt = """
Rate this answer on relevance (0-1) and groundedness (0-1).
Question: {question}
Context: {context}
Answer: {answer}
Respond with JSON: {{"relevance": 0.0, "groundedness": 0.0}}
"""
response = llm.invoke(eval_prompt.format(...))
scores = json.loads(response.content)
```

**Java (from `EvaluationService.java`):**
```java
String prompt = EVAL_PROMPT
    .replace("{question}", question)
    .replace("{context}", context)
    .replace("{answer}", answer);

String response = chatClient.prompt(prompt).call().content();

// Parse JSON from response
int start = response.indexOf('{');
int end   = response.lastIndexOf('}') + 1;
String json = response.substring(start, end);
double relevance    = extractDouble(json, "relevance", 0.5);
double groundedness = extractDouble(json, "groundedness", 0.5);
```

---

## Lesson 06 — Structured Output: Pydantic → BeanOutputConverter

**Python:**
```python
from langchain_core.output_parsers import JsonOutputParser
from pydantic import BaseModel

class EvalResult(BaseModel):
    relevance: float
    groundedness: float

parser = JsonOutputParser(pydantic_object=EvalResult)
chain = prompt | llm | parser
result = chain.invoke({"question": "..."})
print(result.relevance)
```

**Java:**
```java
// Spring AI BeanOutputConverter
BeanOutputConverter<EvaluationResult> converter =
    new BeanOutputConverter<>(EvaluationResult.class);

String format = converter.getFormat();  // JSON schema instructions

String response = chatClient.prompt()
    .user("Evaluate this answer. " + format + "\nAnswer: " + answer)
    .call()
    .content();

EvaluationResult result = converter.convert(response);
System.out.println(result.getRelevance());
```

---

## Lesson 07 — Conversation Memory: MemoryBank → MemoryService

**Python (from `memory/memory_bank.py`):**
```python
memory = MemoryBank(buffer_size=6, summary_threshold=4)
memory.add_exchange(session_id, user_msg, assistant_msg)
context = memory.get_context(session_id)
# context = {history, summary, facts, totalExchanges}
```

**Java (from `MemoryService.java`):**
```java
// Add exchange
memoryService.addExchange(sessionId, userMessage, assistantMessage);

// Get context for prompt injection
Map<String, Object> ctx = memoryService.getContext(sessionId);
String history = (String) ctx.get("history");
String summary = (String) ctx.get("summary");
String facts   = (String) ctx.get("facts");
```

**3-layer memory:**
- Layer 1 — Buffer: last 6 exchanges (full text, in `SessionEntity.buffer`)
- Layer 2 — Summary: LLM-compressed when buffer > 4 (in `SessionEntity.summary`)
- Layer 3 — Facts: extracted key facts (in `SessionEntity.keyFacts`)

Sessions persist as JSON files in `./data/sessions/{sessionId}.json`.

---

## Lesson 08 — Prompt Templates: PromptAssembler → String Templates

**Python:**
```python
from generation.prompts import prompts
prompt = prompts.get("rag_simple").format(context=context, question=question)
```

**Java:**
```java
// Spring AI PromptTemplate
PromptTemplate template = new PromptTemplate("""
    Context: {context}
    Question: {question}
    Answer:
    """);

Prompt prompt = template.create(Map.of(
    "context", context,
    "question", question
));

String answer = chatClient.prompt(prompt).call().content();
```

Or use Java text blocks (simpler for fixed templates):
```java
private static final String RAG_PROMPT = """
    Context documents:
    {context}

    Question: {question}

    Answer based on the context above:
    """;

String userPrompt = RAG_PROMPT
    .replace("{context}", context)
    .replace("{question}", question);
```

---

## Lesson 09 — Guardrails: Python Guardrails → GuardrailService

**Python:**
```python
guardrails = Guardrails(GuardrailConfig())
result = guardrails.check_input(user_message)
if not result["safe"]:
    return f"Blocked: {result['message']}"
clean_text = result["cleaned_text"]
```

**Java (from `GuardrailService.java`):**
```java
SafetyCheckResult result = guardrailService.checkInput(userMessage);
if (result.isBlocked()) {
    return "Blocked: " + result.getMessage();
}
String cleanText = result.getCleanedText();
```

Same 6 categories, same PII types — just Java regex instead of Python regex.

---

## Lesson 10 — PII Detection: Python regex → Java Pattern

**Python:**
```python
_PII_PATTERNS = {
    PIIType.EMAIL: re.compile(r"\b[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}\b"),
    PIIType.SSN:   re.compile(r"\b\d{3}[-\s]?\d{2}[-\s]?\d{4}\b"),
}
```

**Java (from `GuardrailService.java`):**
```java
private static final Map<String, Pattern> PII_PATTERNS = Map.of(
    "EMAIL", Pattern.compile("\\b[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}\\b"),
    "SSN",   Pattern.compile("\\b\\d{3}[-\\s]?\\d{2}[-\\s]?\\d{4}\\b")
);

// Anonymize
for (Map.Entry<String, Pattern> entry : PII_PATTERNS.entrySet()) {
    if (entry.getValue().matcher(text).find()) {
        text = entry.getValue().matcher(text).replaceAll("[" + entry.getKey() + "]");
    }
}
```

---

## Lesson 11 — Input Sanitization: validate_and_sanitize_input → sanitizeInput

**Python:**
```python
def validate_and_sanitize_input(text):
    text = text.replace("\x00", "")
    text = unicodedata.normalize("NFKC", text)
    text = re.sub(r"[\x00-\x08\x0b\x0c\x0e-\x1f\x7f]", "", text)
    return {"valid": True, "sanitized": text}
```

**Java (from `GuardrailService.sanitizeInput()`):**
```java
public String sanitizeInput(String input) {
    if (input == null) return "";
    String result = input.replace("\u0000", "");                          // null bytes
    result = Normalizer.normalize(result, Normalizer.Form.NFKC);          // homoglyphs
    result = result.replaceAll("[\\p{Cntrl}&&[^\t\n\r]]", "");           // control chars
    result = result.replaceAll("\\s{3,}", "  ").strip();                  // whitespace
    return result;
}
```

---

## Lesson 12 — Hybrid Search: BM25 + Vector + RRF

**Python (from `retrieval/hybrid.py`):**
```python
bm25_results = bm25.search(query, top_k=5)
vector_results = vector_store.similarity_search_with_score(query, k=5)
fused = reciprocal_rank_fusion([bm25_results, vector_results], k=60)
```

**Java (from `RetrievalService.java`):**
```java
List<RetrievalResult> bm25Results   = bm25Search(query, topK);
List<RetrievalResult> vectorResults = vectorSearch(query, topK);
List<RetrievalResult> fused         = reciprocalRankFusion(
    List.of(bm25Results, vectorResults), cfg.getRrfK()
);
```

RRF formula (same in both): `score = Σ 1 / (k + rank_i)` where k=60.

---

## Lesson 13 — Streaming: LangChain stream → Spring AI Flux

**Python:**
```python
for chunk in llm.stream(prompt):
    print(chunk.content, end="", flush=True)
```

**Java (from `StreamController.java`):**
```java
@PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
public Flux<String> stream(@RequestBody QuestionRequest request) {
    return chatClient.prompt()
            .system("Answer based on the context.")
            .user(userPrompt)
            .stream()
            .content();   // returns Flux<String>
}
```

The `Flux<String>` is automatically serialized as Server-Sent Events (SSE) by Spring WebFlux. Each token is one SSE event.

---

## Lesson 14 — Function Calling: Python tools → Spring AI @Tool

**Python:**
```python
from langchain.tools import tool

@tool
def get_weather(city: str) -> str:
    """Get current weather for a city."""
    return f"Weather in {city}: 72°F, sunny"

agent = create_react_agent(llm, tools=[get_weather])
```

**Java (Spring AI @Tool):**
```java
@Service
public class WeatherService {

    @Tool(description = "Get current weather for a city")
    public String getWeather(String city) {
        return "Weather in " + city + ": 72°F, sunny";
    }
}

// Register with ChatClient
ChatClient chatClient = ChatClient.builder(chatModel)
    .defaultTools(weatherService)
    .build();

String response = chatClient.prompt()
    .user("What's the weather in Atlanta?")
    .call()
    .content();
// Spring AI automatically calls getWeather("Atlanta") and injects the result
```

This app uses a manual ReAct pattern in `McpChatOrchestrator` instead of `@Tool` — both approaches work.

---

## Lesson 15 — Human Feedback: FeedbackCollector → FeedbackService

**Python:**
```python
feedback.record(question=q, answer=a, rating=5, comment="Great!", session_id=sid)
```

**Java (from `FeedbackService.java`):**
```java
// POST /api/admin/feedback
FeedbackRequest request = new FeedbackRequest();
request.setSessionId("sess-001");
request.setQuestion("What is the vacation policy?");
request.setAnswer("Employees with 3-5 years get 20 days...");
request.setRating(5);
request.setComment("Very accurate");

feedbackService.recordFeedback(request, userId);
// Writes to ./data/feedback.jsonl asynchronously
```

---

## Lesson 16 — RAG Monitoring: RAGQualityMonitor → MetricsService + EvaluationService

**Python:**
```python
monitor = RAGQualityMonitor(window_size=100)
monitor.record(question=q, answer=a, relevance=0.9, groundedness=0.85)
report = monitor.get_health_report()
```

**Java:**
```java
// MetricsService — request-level counters
metricsService.recordRequest(latencyMs, isError, isCacheHit);
Map<String, Object> summary = metricsService.getSummary();
// {totalRequests, errorRate, cacheHitRate, avgLatencyMs}

// EvaluationService — per-answer quality
EvaluationResult quality = evaluationService.evaluate(question, answer, context);
// {relevance, groundedness, overall, passed}

// Micrometer — Prometheus metrics
// rag_requests_total, rag_request_duration_seconds
// → scraped by Prometheus → visualized in Grafana
```

---

## Lesson 17 — API & Auth: FastAPI + JWT → Spring Boot + Spring Security

**Python:**
```python
@app.post("/login")
async def login(form_data: OAuth2PasswordRequestForm = Depends()):
    user = authenticate_user(form_data.username, form_data.password)
    token = create_token(user.user_id, user.username, user.role)
    return {"access_token": token, "token_type": "bearer"}
```

**Java (from `AuthController.java` + `AuthService.java`):**
```java
@PostMapping("/api/auth/login")
public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
    return ResponseEntity.ok(authService.login(request));
}

// AuthService.login()
UserEntity user = userRepository.findByUsername(request.getUsername())
    .orElseThrow(() -> new BusinessException("Invalid credentials", UNAUTHORIZED));
if (!passwordEncoder.matches(request.getPassword(), user.getPassword()))
    throw new BusinessException("Invalid credentials", UNAUTHORIZED);
String token = jwtService.generateToken(user.getUserId(), user.getUsername(), user.getRoleSimple());
return LoginResponse.builder().accessToken(token).role(user.getRoleSimple()).build();
```

---

## Lesson 18 — Configuration: config.yaml dot-access → @ConfigurationProperties

**Python:**
```python
cfg = load_config("config.yaml")
model = cfg.models.generator        # "mistral"
chunk = cfg.ingestion.chunk_size    # 512
```

**Java (from `AppProperties.java`):**
```java
@ConfigurationProperties(prefix = "app")
public class AppProperties {
    private Retrieval retrieval = new Retrieval();
    private Ingestion ingestion = new Ingestion();

    @Data
    public static class Ingestion {
        private int chunkSize = 512;
        private String documentsPath = "./data/documents";
    }
}

// Usage in any Spring bean
@RequiredArgsConstructor
public class MyService {
    private final AppProperties appProperties;

    public void doSomething() {
        int chunkSize = appProperties.getIngestion().getChunkSize();  // 512
    }
}
```

YAML binding is automatic — Spring Boot reads `application.yml` and maps `app.ingestion.chunk-size` to `AppProperties.Ingestion.chunkSize`.
