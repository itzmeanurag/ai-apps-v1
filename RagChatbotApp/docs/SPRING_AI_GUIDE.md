# Spring AI Guide — LangChain to Spring AI Translation

---

## Core Concept Map

| LangChain (Python) | Spring AI (Java) | Notes |
|---|---|---|
| `ChatOllama` | `OllamaChatModel` (auto-configured) | Set via `spring.ai.ollama.chat.model` |
| `OllamaEmbeddings` | `OllamaEmbeddingModel` (auto-configured) | Set via `spring.ai.ollama.embedding.model` |
| `Chroma` vector store | `ChromaVectorStore` (auto-configured) | Set via `spring.ai.vectorstore.chroma.*` |
| `chain = prompt \| llm \| parser` | `ChatClient.prompt().user().call().content()` | Fluent builder, no explicit chain |
| `llm.invoke(prompt)` | `chatClient.prompt(prompt).call().content()` | Synchronous call |
| `llm.stream(prompt)` | `chatClient.prompt().stream().content()` | Returns `Flux<String>` |
| `vectorstore.similarity_search(q, k=5)` | `vectorStore.similaritySearch(SearchRequest.builder().query(q).topK(5).build())` | Returns `List<Document>` |
| `vectorstore.add_documents(docs)` | `vectorStore.add(docs)` | Embeds and stores |
| `doc.page_content` | `doc.getContent()` | **Not** `getText()` in Spring AI 1.0 |
| `doc.metadata` | `doc.getMetadata()` | Returns `Map<String, Object>` |
| `RecursiveCharacterTextSplitter` | `TokenTextSplitter` | Different constructor args |
| `TextLoader` | `TextReader` | `new TextReader(new FileSystemResource(path))` |
| `DirectoryLoader` | Manual file iteration + `TextReader` | No direct equivalent |
| `JsonOutputParser(pydantic_object=X)` | `BeanOutputConverter<X>` | Auto-generates JSON schema |
| `@tool` decorator | `@Tool` annotation | Method-level tool registration |
| `create_react_agent(llm, tools)` | Manual ReAct loop or `@Tool` with `ChatClient` | Both patterns work |
| `ChatPromptTemplate.from_messages` | `ChatClient.prompt().system().user()` | Fluent API |
| `PromptTemplate` | `PromptTemplate` (same name) | `new PromptTemplate(template).create(vars)` |
| `MessageChatMemoryAdvisor` | `MemoryService` (custom) | File-based 3-layer memory |
| `QuestionAnswerAdvisor` | Manual retrieval + prompt injection | More control, same result |

---

## ChatClient — The Central API

Spring AI's `ChatClient` is the equivalent of LangChain's chain composition. Everything flows through it.

### Basic call

```java
// Synchronous
String answer = chatClient.prompt()
    .system("You are a helpful assistant.")
    .user("What is RAG?")
    .call()
    .content();
```

### With variables

```java
String answer = chatClient.prompt()
    .system("You are an HR assistant for {company}.")
    .user("What is the {policy} policy?")
    .call()
    .content(Map.of("company", "ACME", "policy", "vacation"));
```

### Streaming

```java
Flux<String> stream = chatClient.prompt()
    .user("Explain RAG in detail")
    .stream()
    .content();

// Consume
stream.subscribe(token -> System.out.print(token));
```

### Structured output

```java
record EvalResult(double relevance, double groundedness) {}

EvalResult result = chatClient.prompt()
    .user("Evaluate: " + answer)
    .call()
    .entity(EvalResult.class);  // Spring AI auto-parses JSON
```

### With tools (@Tool)

```java
@Service
public class HrTools {
    @Tool(description = "Get employee count for a department")
    public int getHeadcount(String department) {
        return jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM employees WHERE department = ?",
            Integer.class, department);
    }
}

// Register tools with ChatClient
ChatClient chatClient = ChatClient.builder(chatModel)
    .defaultTools(hrTools)
    .build();
```

---

## VectorStore — Document Storage and Retrieval

### Store documents

```java
// Create documents
List<Document> docs = List.of(
    new Document("The vacation policy allows 20 days per year.",
                 Map.of("source", "policy.txt"))
);

// Embed and store (Spring AI handles embedding automatically)
vectorStore.add(docs);
```

### Search

```java
// Basic similarity search
List<Document> results = vectorStore.similaritySearch(
    SearchRequest.builder()
        .query("How many vacation days do I get?")
        .topK(5)
        .build()
);

// With similarity threshold
List<Document> results = vectorStore.similaritySearch(
    SearchRequest.builder()
        .query("vacation policy")
        .topK(5)
        .similarityThreshold(0.7)
        .build()
);

// Access content
for (Document doc : results) {
    System.out.println(doc.getContent());           // text content
    System.out.println(doc.getMetadata().get("source")); // metadata
}
```

---

## Document ETL Pipeline

```java
// 1. Read
TextReader reader = new TextReader(new FileSystemResource("policy.txt"));
List<Document> rawDocs = reader.get();

// 2. Split
// TokenTextSplitter(defaultChunkSize, minChunkSizeChars, minChunkLengthToEmbed, maxNumChunks, keepSeparator)
TokenTextSplitter splitter = new TokenTextSplitter(512, 50, 5, 10000, true);
List<Document> chunks = splitter.apply(rawDocs);

// 3. Enrich metadata
chunks.forEach(chunk -> chunk.getMetadata().put("source", "policy.txt"));

// 4. Store (embeds automatically)
vectorStore.add(chunks);
```

**PDF support:**
```java
// Requires spring-ai-pdf-document-reader dependency
PagePdfDocumentReader reader = new PagePdfDocumentReader(
    new FileSystemResource("document.pdf"),
    PdfDocumentReaderConfig.builder()
        .withPageTopMargin(0)
        .withPageExtractedTextFormatter(ExtractedTextFormatter.defaults())
        .build()
);
List<Document> docs = reader.get();
```

---

## Advisors — Spring AI's Middleware Pattern

Advisors are Spring AI's equivalent of LangChain's chain middleware. They intercept requests and responses.

### Built-in advisors

```java
// QuestionAnswerAdvisor — automatically retrieves context and injects into prompt
ChatClient chatClient = ChatClient.builder(chatModel)
    .defaultAdvisors(new QuestionAnswerAdvisor(vectorStore))
    .build();

// MessageChatMemoryAdvisor — maintains conversation history
ChatMemory memory = new InMemoryChatMemory();
ChatClient chatClient = ChatClient.builder(chatModel)
    .defaultAdvisors(new MessageChatMemoryAdvisor(memory))
    .build();
```

### Custom advisor (equivalent to Python guardrail)

```java
public class GuardrailAdvisor implements RequestResponseAdvisor {

    @Override
    public AdvisedRequest adviseRequest(AdvisedRequest request, Map<String, Object> context) {
        String userMessage = request.userText();
        if (containsUnsafeContent(userMessage)) {
            throw new BusinessException("Content blocked by safety filter");
        }
        return request;
    }

    @Override
    public ChatResponse adviseResponse(ChatResponse response, Map<String, Object> context) {
        String answer = response.getResult().getOutput().getContent();
        if (containsPii(answer)) {
            // Return anonymized version
            return createAnonymizedResponse(response);
        }
        return response;
    }
}
```

This app uses `GuardrailService` directly in `ChatService` instead of an advisor — both approaches are valid.

---

## Auto-Configuration

Spring AI auto-configures beans from `application.yml`. You rarely need to define them manually.

```yaml
spring:
  ai:
    ollama:
      base-url: http://localhost:11434
      chat:
        model: mistral
        options:
          temperature: 0.7
      embedding:
        model: nomic-embed-text
    vectorstore:
      chroma:
        host: localhost
        port: 8000
        collection-name: rag_documents
        initialize-schema: true
```

These YAML properties auto-configure:
- `OllamaChatModel` → injected as `ChatModel`
- `OllamaEmbeddingModel` → injected as `EmbeddingModel`
- `ChromaVectorStore` → injected as `VectorStore`

Your `AiConfig.java` only needs to create the `ChatClient` bean:
```java
@Bean
public ChatClient chatClient(ChatModel chatModel) {
    return ChatClient.builder(chatModel)
            .defaultSystem("You are a helpful assistant.")
            .build();
}
```

---

## Switching LLM Providers

The entire app works with any Spring AI-supported LLM. Change 2 lines:

### OpenAI

```yaml
spring.ai.openai.api-key: ${OPENAI_API_KEY}
spring.ai.openai.chat.model: gpt-4o
```

```xml
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-starter-model-openai</artifactId>
</dependency>
```

### Anthropic Claude

```yaml
spring.ai.anthropic.api-key: ${ANTHROPIC_API_KEY}
spring.ai.anthropic.chat.model: claude-3-5-sonnet-20241022
```

```xml
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-starter-model-anthropic</artifactId>
</dependency>
```

### AWS Bedrock

```yaml
spring.ai.bedrock.aws.region: us-east-1
spring.ai.bedrock.titan.chat.model: amazon.titan-text-express-v1
```

No code changes needed — `ChatClient` is provider-agnostic.

---

## Common Pitfalls

| Pitfall | Wrong | Right |
|---|---|---|
| Document content | `doc.getText()` | `doc.getContent()` |
| TokenTextSplitter args | `new TokenTextSplitter(512, 64)` (overlap) | `new TokenTextSplitter(512, 50, 5, 10000, true)` |
| Streaming return type | `List<String>` | `Flux<String>` |
| Async self-invocation | `@Async` method calling another `@Async` on `this` | Extract to separate `@Async` method or use `ApplicationContext.getBean()` |
| SearchRequest | `new SearchRequest(query, 5)` | `SearchRequest.builder().query(q).topK(5).build()` |
| ChatClient call | `chatClient.call(prompt)` | `chatClient.prompt(prompt).call().content()` |
