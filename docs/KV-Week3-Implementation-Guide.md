# KrishiVaani AI — Week 3 Implementation Guide

**Assignee:** Shantanu · **Week:** 3 · **Epics:** RAG & AI Pipeline, Testing & QA, React Frontend · **Total Effort:** 16 Story Points

---

## 1. Project Inspection Summary & Explicit Assumptions

Before writing code, note the exact stack and structure observed in this repository:

| Layer | Observed in Repository |
| :--- | :--- |
| **Backend Runtime & Build** | Java `21`, Spring Boot `4.1.1`, Maven (`backend/mvnw`, `backend/mvnw.cmd`, `backend/pom.xml`) |
| **Spring AI** | `2.0.1` (`spring-ai-bom`) with `spring-ai-starter-model-openai` and `spring-ai-starter-vector-store-pgvector` |
| **Base Package** | `com.example.krishivaanibackend` (note capitalized `Controller` subpackage; `config`, `dto`, `entity`, `exception`, `repository`, `service` are lowercase) |
| **Existing Controllers** | `AiController`, `AuthController`, `ChatController`, `DocumentController` *(uncommitted local draft)*, `HealthController`, `QuestionController`, `VoiceController` |
| **Existing Services** | `AIService`, `AiServiceImpl`, `AuthService`, `DocumentService` *(uncommitted local draft)*, `EmbeddingService`, `HealthService`, `JwtService`, `QuestionService`, `RagService`, `SpeechService` |
| **Entities & Repositories** | `AgriculturalDocument` / `AgriculturalDocumentRepository`, `Question` / `QuestionRepository`, `User` / `UserRepository` |
| **Config & Exceptions** | `AppConfig`, `DatabaseConfig`, `JwtAuthenicationFilter`, `SecurityConfig`, `SpringAIConfig` (`ChatClient` + `geminiEmbeddingIndexFixer`), `GlobalExceptionHandler`, `ResourceNotFoundException` |
| **Vector Store & AI Providers** | **PgVector** (`public.agricultural_vectors`, `cosine_distance`, `hnsw`, `1536` dims); **Groq** LLM (`openai/gpt-oss-120b`); **Gemini** Embeddings (`gemini-embedding-2-preview`, `1536` dims) |
| **Config Format** | `backend/src/main/resources/application.properties` (and `backend/src/test/resources/application-test.properties` with H2) |
| **Test Setup** | JUnit 5 + Mockito (`@ExtendWith(MockitoExtension.class)`, `@Mock`, `@InjectMocks`), AssertJ, Spring Boot 4 `@WebMvcTest` (`org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest`, `@MockitoBean`) |
| **Frontend Stack** | React `19.2.8`, Vite `8.3.0`, `react-router-dom` `7.18.4`, `bootstrap` `5.3.8`, plain CSS files under `frontend/src/components/` (`Chat.jsx`, `Chat.css`, `Message.jsx`, `LoadingSpinner.jsx`, `ErrorState.jsx`) |

### Explicit Assumptions
1. **Configuration file format:** This repository uses `application.properties`, not `application.yml`. Property snippets below use `.properties` syntax to match `backend/src/main/resources/application.properties`.
2. **Document readers in `pom.xml`:** `spring-ai-commons:2.0.1` already provides `TextReader` and `TokenTextSplitter`, while PDF/DOCX extraction requires adding `spring-ai-tika-document-reader` to `backend/pom.xml`.
3. **Citations contract gap:** `ChatResponseDTO` and `RagService.answerWithRag(query, language)` currently return only a plain answer string with no `sources` list. KV-057 extends `ChatResponseDTO` (or adds a parallel RAG result DTO) so KV-061 can render `sources` in `Message.jsx`.
4. **Security protection:** `SecurityConfig` permits `/api/auth/**`, `/api/v1/health/**`, `/api/v1/ai/**`, and `/api/v1/chat/**`, and requires a JWT `Authorization: Bearer <token>` header for all other routes (including `/api/v1/documents/**` and `/api/v1/knowledge/**`).

---

## 2. Recommended Order of Work & Time Plan

### Recommended Execution Order
1. **KV-056 (5 SP)** — Foundation: adds document reader dependency, `TokenTextSplitter` chunking, metadata tagging, and PgVector ingestion.
2. **KV-057 (3 SP)** — Service & API layer: builds `KnowledgeService` on top of the ingestion + `VectorStore` retrieval pipeline and exposes citation DTOs.
3. **KV-058 (3 SP)** — Happy-path & edge-case JUnit/Mockito service tests for `KnowledgeService`.
4. **KV-059 (2 SP)** — Failure-mode & exception Mockito tests (`assertThrows`, `doThrow`, `verifyNoInteractions`, `ArgumentCaptor`).
5. **KV-061 (3 SP)** — React `SourceCard` + `SourceList` UI wired into `Message.jsx` and `Chat.jsx`.

### Rough Time Plan (16 Story Points)

| Order | Ticket | Priority | Story Points | Estimated Effort | Focus |
| :---: | :--- | :--- | :---: | :--- | :--- |
| 1 | **KV-056** | High | 5 SP | 5–6 hrs | Tika/Text reader, `TokenTextSplitter`, metadata, PgVector write |
| 2 | **KV-057** | Medium | 3 SP | 3–4 hrs | `KnowledgeService`, DTOs, custom exception, RAG citation wiring |
| 3 | **KV-058** | Medium | 3 SP | 2.5–3 hrs | Unit tests for ingestion, retrieval, empty/edge cases |
| 4 | **KV-059** | Medium | 2 SP | 2 hrs | Unit tests for invalid files, embedding/vector store failures |
| 5 | **KV-061** | Medium | 3 SP | 3 hrs | `SourceCard`, `SourceList`, CSS, `Message.jsx` & `Chat.jsx` integration |

---

## 3. End-to-End Data Flow

```mermaid
flowchart LR
    U[Admin / Farmer Client] -->|POST /api/v1/documents/upload\nMultipart or JSON + JWT| DC[DocumentController / KnowledgeController]
    DC --> KS[KnowledgeService]
    KS -->|Read PDF/TXT/DOCX| DR[TikaDocumentReader / TextReader]
    DR -->|Raw Documents| TS[TokenTextSplitter\nChunk + Metadata]
    TS -->|Chunks + source, page, chunkId| EMB[Gemini Embedding Model\ngemini-embedding-2-preview]
    EMB -->|1536-d Vectors| PGV[(PgVector\npublic.agricultural_vectors)]
    KS -->|Persist metadata| PG[(PostgreSQL\nagricultural_documents)]

    F[Farmer in React Chat UI] -->|POST /api/v1/chat/message| CC[ChatController]
    CC --> RAG[RagService / KnowledgeService]
    RAG -->|similaritySearch topK & threshold| PGV
    PGV -->|Top-K Chunks + Metadata + Scores| RAG
    RAG -->|Prompt + Context| LLM[Groq LLM\nopenai/gpt-oss-120b]
    LLM -->|Answer Text| CC
    CC -->|ChatResponseDTO\nanswer + sources| UI[Chat.jsx -> Message.jsx\nSourceList -> SourceCard]
```

---

## KV-056 (High, 5 SP): Integrate Spring AI Document Ingestion Pipeline

### 1. Goal
Build a reusable Spring AI ingestion pipeline that reads uploaded agricultural documents (PDF, DOCX, TXT), splits them into token-sized chunks with rich metadata (`source`, `page`, `chunkId`, `category`), generates 1536-dimensional Gemini embeddings, and stores the chunks in PgVector.

### 2. Prerequisites and Dependencies
- PostgreSQL with `pgvector` extension running and configured in `backend/src/main/resources/application.properties` (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `GEMINI_API_KEY`).
- Existing `SpringAIConfig.java` (`geminiEmbeddingIndexFixer` bean ensures Gemini OpenAI-compatible embedding responses include `index`, `model`, and `usage`).
- Existing `AgriculturalDocument.java` and `AgriculturalDocumentRepository.java`.
- New Maven dependency: `spring-ai-tika-document-reader` (managed by `spring-ai-bom:2.0.1`).

### 3. Files to Create or Modify
- **Modify:** `backend/pom.xml`
- **Modify:** `backend/src/main/resources/application.properties`
- **Create:** `backend/src/main/java/com/example/krishivaanibackend/exception/KnowledgeIngestionException.java`
- **Create:** `backend/src/main/java/com/example/krishivaanibackend/service/DocumentIngestionPipeline.java`

### 4. Step-by-Step Instructions
1. Add `spring-ai-tika-document-reader` to `backend/pom.xml` (no `<version>` needed because `spring-ai-bom:2.0.1` manages it).
2. Add Spring multipart upload limits and custom `krishivaani.ingestion.*` chunking properties to `application.properties`.
3. Create `KnowledgeIngestionException` so unreadable, empty, or oversized files fail with a clear domain exception.
4. Create `DocumentIngestionPipeline`:
   - Validate the `MultipartFile` or raw text input.
   - Read plain `.txt`/`.md` files with `TextReader` (or PDF/DOCX/HTML with `TikaDocumentReader`).
   - Split extracted `Document` objects using `TokenTextSplitter.builder()` (Spring AI 2.0.1 API).
   - Enrich every chunk's `metadata` map with `documentId`, `title`, `source`, `sourceUrl`, `category`, `page`, `chunkIndex`, and `chunkId`.
   - Call `vectorStore.add(chunks)` to embed and store in `public.agricultural_vectors`.

### 5. Reference Code

#### `backend/pom.xml` (add inside `<dependencies>`)
```xml
        <!-- Spring AI Document Readers (PDF, DOCX, HTML, TXT via Apache Tika) -->
        <dependency>
            <groupId>org.springframework.ai</groupId>
            <artifactId>spring-ai-tika-document-reader</artifactId>
        </dependency>
```

#### `backend/src/main/resources/application.properties` (append)
```properties
# ── Multipart Upload Limits ─────────────────────────────────
spring.servlet.multipart.max-file-size=25MB
spring.servlet.multipart.max-request-size=25MB

# ── RAG Document Ingestion & Chunking ───────────────────────
krishivaani.ingestion.chunk-size=500
krishivaani.ingestion.min-chunk-size-chars=200
krishivaani.ingestion.min-chunk-length-to-embed=20
krishivaani.ingestion.max-num-chunks=500
```

#### `backend/src/main/java/com/example/krishivaanibackend/exception/KnowledgeIngestionException.java`
```java
package com.example.krishivaanibackend.exception;

/**
 * Thrown when a knowledge document cannot be parsed, chunked, embedded, or stored in PgVector.
 */
public class KnowledgeIngestionException extends RuntimeException {

    public KnowledgeIngestionException(String message) {
        super(message);
    }

    public KnowledgeIngestionException(String message, Throwable cause) {
        super(message, cause);
    }
}
```

#### `backend/src/main/java/com/example/krishivaanibackend/service/DocumentIngestionPipeline.java`
```java
package com.example.krishivaanibackend.service;

import com.example.krishivaanibackend.entity.AgriculturalDocument;
import com.example.krishivaanibackend.exception.KnowledgeIngestionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.TextReader;
import org.springframework.ai.reader.tika.TikaDocumentReader;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.InputStreamResource;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class DocumentIngestionPipeline {

    private static final Logger log = LoggerFactory.getLogger(DocumentIngestionPipeline.class);

    private final VectorStore vectorStore;
    private final TokenTextSplitter textSplitter;

    public DocumentIngestionPipeline(
            VectorStore vectorStore,
            @Value("${krishivaani.ingestion.chunk-size:500}") int chunkSize,
            @Value("${krishivaani.ingestion.min-chunk-size-chars:200}") int minChunkSizeChars,
            @Value("${krishivaani.ingestion.min-chunk-length-to-embed:20}") int minChunkLengthToEmbed,
            @Value("${krishivaani.ingestion.max-num-chunks:500}") int maxNumChunks
    ) {
        this.vectorStore = vectorStore;
        // Spring AI 2.0.1: constructors are deprecated; use TokenTextSplitter.builder()
        this.textSplitter = TokenTextSplitter.builder()
                .withChunkSize(chunkSize)
                .withMinChunkSizeChars(minChunkSizeChars)
                .withMinChunkLengthToEmbed(minChunkLengthToEmbed)
                .withMaxNumChunks(maxNumChunks)
                .withKeepSeparator(true)
                .build();
    }

    /**
     * Reads text from an uploaded file (TXT via TextReader, PDF/DOCX/etc. via TikaDocumentReader).
     */
    public List<Document> extractDocuments(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new KnowledgeIngestionException("Uploaded file must not be null or empty.");
        }

        String filename = file.getOriginalFilename() != null ? file.getOriginalFilename() : "uploaded-document";
        try {
            InputStreamResource resource = new InputStreamResource(file.getInputStream()) {
                @Override
                public String getFilename() {
                    return filename;
                }
            };

            List<Document> rawDocs;
            if (filename.toLowerCase().endsWith(".txt") || filename.toLowerCase().endsWith(".md")) {
                TextReader textReader = new TextReader(resource);
                textReader.setCharset(StandardCharsets.UTF_8);
                rawDocs = textReader.get();
            } else {
                TikaDocumentReader tikaReader = new TikaDocumentReader(resource);
                rawDocs = tikaReader.get();
            }

            if (rawDocs == null || rawDocs.isEmpty() || rawDocs.stream().allMatch(d -> d.getText() == null || d.getText().isBlank())) {
                throw new KnowledgeIngestionException("No readable text could be extracted from file: " + filename);
            }
            return rawDocs;
        } catch (IOException ex) {
            throw new KnowledgeIngestionException("Failed to read uploaded file: " + filename, ex);
        } catch (KnowledgeIngestionException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new KnowledgeIngestionException("Document parsing failed for file: " + filename, ex);
        }
    }

    /**
     * Splits raw documents into token-bounded chunks, attaches citation metadata, and stores vectors in PgVector.
     *
     * @return number of chunks embedded and written to VectorStore
     */
    public int chunkAndStore(List<Document> rawDocuments, AgriculturalDocument savedEntity, String sourceUrl) {
        if (rawDocuments == null || rawDocuments.isEmpty()) {
            throw new KnowledgeIngestionException("Cannot ingest empty document list.");
        }

        List<Document> chunks = textSplitter.apply(rawDocuments);
        if (chunks.isEmpty()) {
            throw new KnowledgeIngestionException("Text splitting produced zero valid chunks.");
        }

        List<Document> enrichedChunks = new ArrayList<>(chunks.size());
        for (int i = 0; i < chunks.size(); i++) {
            Document chunk = chunks.get(i);
            Map<String, Object> metadata = new HashMap<>(chunk.getMetadata());

            String docIdStr = savedEntity.getId() != null ? String.valueOf(savedEntity.getId()) : "unsaved";
            String chunkId = docIdStr + "-chunk-" + i;

            metadata.put("documentId", docIdStr);
            metadata.put("title", savedEntity.getTitle());
            metadata.put("source", savedEntity.getSource() != null ? savedEntity.getSource() : "Unknown Source");
            metadata.put("category", savedEntity.getCategory() != null ? savedEntity.getCategory() : "general");
            metadata.put("chunkIndex", i);
            metadata.put("chunkId", chunkId);
            if (sourceUrl != null && !sourceUrl.isBlank()) {
                metadata.put("sourceUrl", sourceUrl.trim());
            }
            // Preserve page_number if provided by PDF/Tika reader, normalized under "page"
            if (!metadata.containsKey("page") && metadata.containsKey("page_number")) {
                metadata.put("page", metadata.get("page_number"));
            }

            enrichedChunks.add(new Document(chunk.getText(), metadata));
        }

        try {
            vectorStore.add(enrichedChunks);
            log.info("Stored {} chunks in PgVector for documentId={}, title='{}'",
                    enrichedChunks.size(), savedEntity.getId(), savedEntity.getTitle());
            return enrichedChunks.size();
        } catch (Exception ex) {
            throw new KnowledgeIngestionException(
                    "Failed to embed or store chunks in PgVector for document: " + savedEntity.getTitle(), ex);
        }
    }

    /**
     * Convenience helper for plain-text documents (used by JSON upload or DB seeding).
     */
    public int ingestPlainText(AgriculturalDocument savedEntity, String sourceUrl) {
        if (savedEntity == null || savedEntity.getContent() == null || savedEntity.getContent().isBlank()) {
            throw new KnowledgeIngestionException("Document content must not be null or blank.");
        }
        Document raw = new Document(savedEntity.getContent(), Map.of("title", savedEntity.getTitle()));
        return chunkAndStore(List.of(raw), savedEntity, sourceUrl);
    }
}
```

### 6. How to Verify
```bash
cd backend
./mvnw clean compile
```
Verify `DocumentIngestionPipeline` compiles cleanly with Spring AI `2.0.1` and `TikaDocumentReader` resolves from `spring-ai-tika-document-reader`.

### 7. Definition of Done Checklist
- [ ] `spring-ai-tika-document-reader` added to `backend/pom.xml`.
- [ ] Chunking and multipart properties added to `application.properties`.
- [ ] `KnowledgeIngestionException.java` created.
- [ ] `DocumentIngestionPipeline.java` extracts TXT/PDF/DOCX, splits via `TokenTextSplitter.builder()`, attaches `documentId`, `title`, `source`, `category`, `page`, `chunkId`, and calls `vectorStore.add(...)`.
- [ ] `./mvnw clean compile` succeeds with zero errors.

### 8. Common Mistakes & Gotchas
- **Spring AI 2.0.1 `Document.getText()` vs `getContent()`:** `Document.getContent()` was removed in Spring AI 1.0/2.0; always call `chunk.getText()`.
- **Deprecated `new TokenTextSplitter(...)`:** In Spring AI `2.0.1`, all constructors on `TokenTextSplitter` are marked `@Deprecated(since = "2.0.0-M3", forRemoval = true)`. Use `TokenTextSplitter.builder()...build()`.
- **PgVector metadata filtering:** PgVector stores `metadata` as `jsonb`. Only put JSON-serializable primitives/strings (`String`, `Integer`, `Long`, `Boolean`) in metadata; avoid `null` values (`Map.of(...)` throws `NullPointerException` on `null`).
- **Gemini embedding response quirk:** Do not remove `geminiEmbeddingIndexFixer()` in `SpringAIConfig.java`, or batch chunk embedding calls (`vectorStore.add(enrichedChunks)`) will fail with `OpenAIInvalidDataException: index is not set`.

---

## KV-057 (Medium, 3 SP): Create `KnowledgeService` Layer in Spring Boot

### 1. Goal
Create a clean `KnowledgeService` interface and `KnowledgeServiceImpl` that orchestrates document ingestion, semantic retrieval (`topK` + `similarityThreshold`), and structured `SourceCitationDTO` generation, and wire citations into `RagService` and `ChatController`.

### 2. Prerequisites and Dependencies
- **KV-056** completed (`DocumentIngestionPipeline` and `KnowledgeIngestionException`).
- Existing `AgriculturalDocumentRepository`, `VectorStore`, `GlobalExceptionHandler`, `ChatResponseDTO`, `RagService`, and `ChatController`.

### 3. Files to Create or Modify
- **Create:** `backend/src/main/java/com/example/krishivaanibackend/dto/SourceCitationDTO.java`
- **Create:** `backend/src/main/java/com/example/krishivaanibackend/dto/KnowledgeSearchResponseDTO.java`
- **Create:** `backend/src/main/java/com/example/krishivaanibackend/service/KnowledgeService.java`
- **Create:** `backend/src/main/java/com/example/krishivaanibackend/service/KnowledgeServiceImpl.java`
- **Create:** `backend/src/main/java/com/example/krishivaanibackend/Controller/KnowledgeController.java`
- **Modify:** `backend/src/main/java/com/example/krishivaanibackend/dto/ChatResponseDTO.java` (add `sources` field)
- **Modify:** `backend/src/main/java/com/example/krishivaanibackend/service/RagService.java` (return answer + citations)
- **Modify:** `backend/src/main/java/com/example/krishivaanibackend/Controller/ChatController.java` (include citations in `ChatResponseDTO`)
- **Modify:** `backend/src/main/java/com/example/krishivaanibackend/exception/GlobalExceptionHandler.java` (handle `KnowledgeIngestionException`)

### 4. Step-by-Step Instructions
1. Create `SourceCitationDTO` holding `title`, `source`, `category`, `page`, `chunkId`, `sourceUrl`, `excerpt`, and `score`.
2. Create `KnowledgeSearchResponseDTO` to return search results + chunk count.
3. Define the `KnowledgeService` interface (`ingestFile`, `ingestText`, `retrieveRelevantDocuments`, `retrieveCitations`).
4. Implement `KnowledgeServiceImpl`:
   - Validate inputs (null/blank checks).
   - Save `AgriculturalDocument` via `AgriculturalDocumentRepository`, then delegate chunking/embedding to `DocumentIngestionPipeline`.
   - Execute `vectorStore.similaritySearch(SearchRequest.builder()...)` with bounded `topK` and `similarityThreshold`, mapping each Spring AI `Document` into a `SourceCitationDTO`.
5. Update `GlobalExceptionHandler` to map `KnowledgeIngestionException` to `422 Unprocessable Entity` (or `400 Bad Request` for invalid files) using `ErrorResponseDTO`—and **remove/fix** the catch-all `@ExceptionHandler(RuntimeException.class)` ambiguity if it shadows your custom handler.
6. Update `RagService` (add `answerWithCitations(query, language)` returning a record with `answer` and `List<SourceCitationDTO>`) and pass `sources` into `ChatResponseDTO` in `ChatController`.
7. Add `KnowledgeController` (`POST /api/v1/knowledge/upload` for multipart file upload and `GET /api/v1/knowledge/search?query=...&topK=4`) for direct ingestion and retrieval testing.

### 5. Reference Code

#### `backend/src/main/java/com/example/krishivaanibackend/dto/SourceCitationDTO.java`
```java
package com.example.krishivaanibackend.dto;

import org.springframework.ai.document.Document;

import java.util.Map;

public class SourceCitationDTO {

    private String title;
    private String source;
    private String category;
    private Integer page;
    private String chunkId;
    private String sourceUrl;
    private String excerpt;
    private Double score;

    public SourceCitationDTO() {}

    public static SourceCitationDTO from(Document doc) {
        Map<String, Object> meta = doc.getMetadata();
        SourceCitationDTO dto = new SourceCitationDTO();
        dto.title = metaString(meta, "title", "Agricultural Reference");
        dto.source = metaString(meta, "source", "KrishiVaani Knowledge Base");
        dto.category = metaString(meta, "category", "general");
        dto.page = metaInteger(meta, "page");
        dto.chunkId = metaString(meta, "chunkId", doc.getId());
        dto.sourceUrl = metaString(meta, "sourceUrl", null);
        dto.score = doc.getScore();

        String text = doc.getText() != null ? doc.getText().trim() : "";
        dto.excerpt = text.length() > 220 ? text.substring(0, 217) + "..." : text;
        return dto;
    }

    private static String metaString(Map<String, Object> meta, String key, String fallback) {
        if (meta == null || !meta.containsKey(key) || meta.get(key) == null) {
            return fallback;
        }
        String val = String.valueOf(meta.get(key)).trim();
        return val.isEmpty() ? fallback : val;
    }

    private static Integer metaInteger(Map<String, Object> meta, String key) {
        if (meta == null || !meta.containsKey(key) || meta.get(key) == null) {
            return null;
        }
        Object val = meta.get(key);
        if (val instanceof Number n) {
            return n.intValue();
        }
        try {
            return Integer.parseInt(String.valueOf(val).trim());
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public Integer getPage() { return page; }
    public void setPage(Integer page) { this.page = page; }
    public String getChunkId() { return chunkId; }
    public void setChunkId(String chunkId) { this.chunkId = chunkId; }
    public String getSourceUrl() { return sourceUrl; }
    public void setSourceUrl(String sourceUrl) { this.sourceUrl = sourceUrl; }
    public String getExcerpt() { return excerpt; }
    public void setExcerpt(String excerpt) { this.excerpt = excerpt; }
    public Double getScore() { return score; }
    public void setScore(Double score) { this.score = score; }
}
```

#### `backend/src/main/java/com/example/krishivaanibackend/dto/KnowledgeSearchResponseDTO.java`
```java
package com.example.krishivaanibackend.dto;

import java.util.List;

public record KnowledgeSearchResponseDTO(
        String query,
        int totalResults,
        List<SourceCitationDTO> citations
) {}
```

#### `backend/src/main/java/com/example/krishivaanibackend/service/KnowledgeService.java`
```java
package com.example.krishivaanibackend.service;

import com.example.krishivaanibackend.dto.SourceCitationDTO;
import com.example.krishivaanibackend.entity.AgriculturalDocument;
import org.springframework.ai.document.Document;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface KnowledgeService {

    IngestResult ingestFile(MultipartFile file, String title, String category, String source, String sourceUrl);

    IngestResult ingestText(String title, String content, String category, String source, String sourceUrl);

    List<Document> retrieveRelevantDocuments(String query, int topK, double similarityThreshold);

    List<SourceCitationDTO> retrieveCitations(String query, int topK, double similarityThreshold);

    record IngestResult(AgriculturalDocument document, int chunksStored) {}
}
```

#### `backend/src/main/java/com/example/krishivaanibackend/service/KnowledgeServiceImpl.java`
```java
package com.example.krishivaanibackend.service;

import com.example.krishivaanibackend.dto.SourceCitationDTO;
import com.example.krishivaanibackend.entity.AgriculturalDocument;
import com.example.krishivaanibackend.exception.KnowledgeIngestionException;
import com.example.krishivaanibackend.repository.AgriculturalDocumentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class KnowledgeServiceImpl implements KnowledgeService {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeServiceImpl.class);
    public static final int DEFAULT_TOP_K = 4;
    public static final double DEFAULT_SIMILARITY_THRESHOLD = 0.3;

    private final AgriculturalDocumentRepository documentRepository;
    private final DocumentIngestionPipeline ingestionPipeline;
    private final VectorStore vectorStore;

    public KnowledgeServiceImpl(
            AgriculturalDocumentRepository documentRepository,
            DocumentIngestionPipeline ingestionPipeline,
            VectorStore vectorStore
    ) {
        this.documentRepository = documentRepository;
        this.ingestionPipeline = ingestionPipeline;
        this.vectorStore = vectorStore;
    }

    @Override
    public IngestResult ingestFile(MultipartFile file, String title, String category, String source, String sourceUrl) {
        if (file == null || file.isEmpty()) {
            throw new KnowledgeIngestionException("File must not be null or empty.");
        }

        List<Document> extracted = ingestionPipeline.extractDocuments(file);
        String combinedText = extracted.stream()
                .map(Document::getText)
                .filter(t -> t != null && !t.isBlank())
                .collect(Collectors.joining("\n\n"));

        String resolvedTitle = (title != null && !title.isBlank())
                ? title.trim()
                : (file.getOriginalFilename() != null ? file.getOriginalFilename() : "Untitled Document");

        AgriculturalDocument saved = documentRepository.save(
                new AgriculturalDocument(resolvedTitle, combinedText, category, source)
        );

        int chunksStored = ingestionPipeline.chunkAndStore(extracted, saved, sourceUrl);
        return new IngestResult(saved, chunksStored);
    }

    @Override
    public IngestResult ingestText(String title, String content, String category, String source, String sourceUrl) {
        if (title == null || title.isBlank()) {
            throw new KnowledgeIngestionException("Document title must not be blank.");
        }
        if (content == null || content.isBlank()) {
            throw new KnowledgeIngestionException("Document content must not be blank.");
        }

        AgriculturalDocument saved = documentRepository.save(
                new AgriculturalDocument(title.trim(), content, category, source)
        );
        int chunksStored = ingestionPipeline.ingestPlainText(saved, sourceUrl);
        return new IngestResult(saved, chunksStored);
    }

    @Override
    public List<Document> retrieveRelevantDocuments(String query, int topK, double similarityThreshold) {
        if (query == null || query.isBlank()) {
            throw new IllegalArgumentException("Search query must not be null or blank.");
        }

        int effectiveTopK = topK > 0 ? topK : DEFAULT_TOP_K;
        double effectiveThreshold = (similarityThreshold >= 0.0 && similarityThreshold <= 1.0)
                ? similarityThreshold
                : DEFAULT_SIMILARITY_THRESHOLD;

        List<Document> results = vectorStore.similaritySearch(
                SearchRequest.builder()
                        .query(query.trim())
                        .topK(effectiveTopK)
                        .similarityThreshold(effectiveThreshold)
                        .build()
        );
        log.info("Knowledge retrieval: query='{}', topK={}, threshold={}, hits={}",
                query, effectiveTopK, effectiveThreshold, results != null ? results.size() : 0);

        return results != null ? results : List.of();
    }

    @Override
    public List<SourceCitationDTO> retrieveCitations(String query, int topK, double similarityThreshold) {
        return retrieveRelevantDocuments(query, topK, similarityThreshold)
                .stream()
                .map(SourceCitationDTO::from)
                .toList();
    }
}
```

#### `backend/src/main/java/com/example/krishivaanibackend/Controller/KnowledgeController.java`
```java
package com.example.krishivaanibackend.Controller;
 

@RestController
@RequestMapping("/api/v1/knowledge")
public class KnowledgeController {

    private final KnowledgeService knowledgeService;

    public KnowledgeController(KnowledgeService knowledgeService) {
        this.knowledgeService = knowledgeService;
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<Map<String, Object>>> uploadKnowledgeFile(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "title", required = false) String title,
            @RequestParam(value = "category", required = false) String category,
            @RequestParam(value = "source", required = false) String source,
            @RequestParam(value = "sourceUrl", required = false) String sourceUrl
    ) {
        KnowledgeService.IngestResult result = knowledgeService.ingestFile(file, title, category, source, sourceUrl);
        Map<String, Object> payload = Map.of(
                "documentId", result.document().getId(),
                "title", result.document().getTitle(),
                "chunksStored", result.chunksStored()
        );
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(payload, "Document ingested into knowledge base."));
    }

    @GetMapping("/search")
    public ResponseEntity<ApiResponse<KnowledgeSearchResponseDTO>> searchKnowledge(
            @RequestParam("query") String query,
            @RequestParam(value = "topK", defaultValue = "4") int topK,
            @RequestParam(value = "threshold", defaultValue = "0.3") double threshold
    ) {
        List<SourceCitationDTO> citations = knowledgeService.retrieveCitations(query, topK, threshold);
        KnowledgeSearchResponseDTO response = new KnowledgeSearchResponseDTO(query, citations.size(), citations);
        return ResponseEntity.ok(ApiResponse.ok(response, "Knowledge search completed."));
    }
}
```

#### Updates to `GlobalExceptionHandler.java`, `ChatResponseDTO.java`, `RagService.java`, and `ChatController.java`

In `GlobalExceptionHandler.java` (add handler for `KnowledgeIngestionException` and `IllegalArgumentException`, and **remove** the conflicting `handleRuntimeException` method that catches all `RuntimeException`s and overrides `handleNotFound`):
```java
    @ExceptionHandler(KnowledgeIngestionException.class)
    public ResponseEntity<ErrorResponseDTO> handleKnowledgeIngestion(
            KnowledgeIngestionException ex,
            HttpServletRequest request) {
        ErrorResponseDTO body = new ErrorResponseDTO(
                422, "Unprocessable Entity", ex.getMessage(),
                List.of(), request.getRequestURI());
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(body);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponseDTO> handleIllegalArgument(
            IllegalArgumentException ex,
            HttpServletRequest request) {
        ErrorResponseDTO body = new ErrorResponseDTO(
                400, "Bad Request", ex.getMessage(),
                List.of(), request.getRequestURI());
        return ResponseEntity.badRequest().body(body);
    }
```

In `ChatResponseDTO.java` (add `sources` field + `from(Question, List<SourceCitationDTO>)`, keeping existing `from(Question)` backward-compatible):
```java
    private List<SourceCitationDTO> sources = List.of();

    public static ChatResponseDTO from(Question question, List<SourceCitationDTO> sources) {
        ChatResponseDTO dto = from(question);
        dto.sources = sources != null ? sources : List.of();
        return dto;
    }

    public List<SourceCitationDTO> getSources() { return sources; }
```

In `RagService.java` (add `RagAnswerResult` + `answerWithCitations(...)` delegating retrieval to `KnowledgeService` or `VectorStore`, while keeping `answerWithRag(query, language)` intact for `AiController` and `RagServiceTest`):
```java
    public record RagAnswerResult(String answer, List<SourceCitationDTO> sources) {}

    public RagAnswerResult answerWithCitations(String query, String language) {
        List<Document> docs = vectorStore.similaritySearch(
                SearchRequest.builder()
                        .query(query)
                        .topK(TOP_K)
                        .similarityThreshold(SIMILARITY_THRESHOLD)
                        .build()
        );
        List<SourceCitationDTO> citations = docs.stream()
                .map(SourceCitationDTO::from)
                .toList();
        String answer = generateAnswerFromDocs(query, language, docs); // extract existing prompt+LLM logic
        return new RagAnswerResult(answer, citations);
    }
```

In `ChatController.java` (`sendMessage` uses `ragService.answerWithCitations(...)` and returns `ChatResponseDTO.from(updated, ragResult.sources())`):
```java
        RagService.RagAnswerResult ragResult = ragService.answerWithCitations(
                request.getContent(),
                request.getLanguage()
        );
        Question updated = questionService.updateAnswer(saved.getId(), ragResult.answer());
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.ok(
                        ChatResponseDTO.from(updated, ragResult.sources()),
                        "Answer generated successfully"
                ));
```

### 6. How to Verify
```bash
# Upload a PDF/TXT document (requires JWT token)
curl -X POST http://localhost:8080/api/v1/knowledge/upload \
  -H "Authorization: Bearer <YOUR_JWT_TOKEN>" \
  -F "file=@docs/agricultural_sources/raw/ICAR/English/wheat.pdf" \
  -F "title=ICAR Wheat Advisory" \
  -F "category=crop-management" \
  -F "source=ICAR Portal" \
  -F "sourceUrl=https://icar.org.in"

# Search knowledge base with citations
curl "http://localhost:8080/api/v1/knowledge/search?query=wheat%20rust&topK=4&threshold=0.3" \
  -H "Authorization: Bearer <YOUR_JWT_TOKEN>"
```
Expected `POST /api/v1/chat/message` response now includes `"sources": [ { "title": "...", "source": "...", "page": ..., "chunkId": "...", "sourceUrl": "...", "excerpt": "...", "score": ... } ]`.

### 7. Definition of Done Checklist
- [ ] `KnowledgeService` interface and `KnowledgeServiceImpl` created.
- [ ] `SourceCitationDTO` and `KnowledgeSearchResponseDTO` created.
- [ ] `KnowledgeController` exposes `POST /api/v1/knowledge/upload` and `GET /api/v1/knowledge/search`.
- [ ] `ChatResponseDTO` includes `sources` and `ChatController` populates them via `RagService`.
- [ ] `GlobalExceptionHandler` maps `KnowledgeIngestionException` cleanly.
- [ ] Existing `ChatControllerTest` and `RagServiceTest` still pass (`./mvnw test`).

### 8. Common Mistakes & Gotchas
- **`GlobalExceptionHandler` `RuntimeException` trap:** Currently `GlobalExceptionHandler` has `@ExceptionHandler(RuntimeException.class)`. In Spring MVC, a `RuntimeException` handler in the same `@RestControllerAdvice` can clash with or shadow subclass handlers; remove it or make specific exception handlers explicit.
- **`ChatControllerTest` mock breakage:** If `ChatController` switches from `ragService.answerWithRag(...)` to `ragService.answerWithCitations(...)`, update `ChatControllerTest` stubs to mock `answerWithCitations(...)` as well.
- **Spring Security:** `/api/v1/knowledge/**` is protected by `.anyRequest().authenticated()` in `SecurityConfig.java`, so include a Bearer JWT token when testing with curl/Postman.

---

## KV-058 (Medium, 3 SP): Write JUnit Service-Layer Tests for `KnowledgeService`

### 1. Goal
Write fast, isolated JUnit 5 + Mockito unit tests for `KnowledgeServiceImpl` covering happy-path file/text ingestion, semantic search returning mapped `SourceCitationDTO`s, empty search results, and default/edge-case parameters.

### 2. Prerequisites and Dependencies
- **KV-057** implemented (`KnowledgeServiceImpl`, `DocumentIngestionPipeline`, `SourceCitationDTO`, `AgriculturalDocumentRepository`).
- `spring-boot-starter-test` present in `backend/pom.xml` (provides JUnit 5, Mockito, AssertJ).

### 3. Files to Create or Modify
- **Create:** `backend/src/test/java/com/example/krishivaanibackend/service/KnowledgeServiceTest.java`

### 4. Step-by-Step Instructions
1. Create `KnowledgeServiceTest` under `backend/src/test/java/com/example/krishivaanibackend/service/` annotated with `@ExtendWith(MockitoExtension.class)`.
2. Mock `AgriculturalDocumentRepository`, `DocumentIngestionPipeline`, and `VectorStore` with `@Mock`, and inject them into `KnowledgeServiceImpl` with `@InjectMocks`.
3. Write tests for:
   - `ingestFile` happy path (verifies entity save + chunk storage + title fallback to original filename when title is blank).
   - `ingestText` happy path (saves `AgriculturalDocument` and delegates to `ingestPlainText`).
   - `retrieveCitations` happy path (verifies `SearchRequest` values using `ArgumentCaptor` and verifies `SourceCitationDTO` mapping including `page`, `sourceUrl`, `chunkId`, `excerpt` truncation).
   - `retrieveCitations` when `VectorStore` returns an empty list (returns empty list, does not throw).
   - `retrieveRelevantDocuments` when `topK <= 0` or `similarityThreshold < 0` or `> 1` (falls back to `DEFAULT_TOP_K = 4` and `DEFAULT_SIMILARITY_THRESHOLD = 0.3`).

### 5. Reference Code

#### `backend/src/test/java/com/example/krishivaanibackend/service/KnowledgeServiceTest.java`
```java
package com.example.krishivaanibackend.service;

import com.example.krishivaanibackend.dto.SourceCitationDTO;
import com.example.krishivaanibackend.entity.AgriculturalDocument;
import com.example.krishivaanibackend.repository.AgriculturalDocumentRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class KnowledgeServiceTest {

    @Mock
    private AgriculturalDocumentRepository documentRepository;

    @Mock
    private DocumentIngestionPipeline ingestionPipeline;

    @Mock
    private VectorStore vectorStore;

    @InjectMocks
    private KnowledgeServiceImpl knowledgeService;

    @Captor
    private ArgumentCaptor<SearchRequest> searchRequestCaptor;

    @Captor
    private ArgumentCaptor<AgriculturalDocument> documentEntityCaptor;

    @Test
    @DisplayName("ingestFile saves entity and stores chunks via pipeline")
    void ingestFile_happyPath_savesAndEmbedsChunks() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "wheat-guide.txt",
                "text/plain",
                "Apply Propiconazole 25 EC at 1 ml/litre.".getBytes(StandardCharsets.UTF_8)
        );
        List<Document> extracted = List.of(new Document("Apply Propiconazole 25 EC at 1 ml/litre."));
        AgriculturalDocument savedEntity = new AgriculturalDocument(
                "Wheat Guide", "Apply Propiconazole 25 EC at 1 ml/litre.", "pest-control", "ICAR");

        when(ingestionPipeline.extractDocuments(file)).thenReturn(extracted);
        when(documentRepository.save(any(AgriculturalDocument.class))).thenReturn(savedEntity);
        when(ingestionPipeline.chunkAndStore(extracted, savedEntity, "https://icar.org.in")).thenReturn(2);

        KnowledgeService.IngestResult result = knowledgeService.ingestFile(
                file, "Wheat Guide", "pest-control", "ICAR", "https://icar.org.in");

        assertThat(result.document()).isSameAs(savedEntity);
        assertThat(result.chunksStored()).isEqualTo(2);
        verify(documentRepository).save(documentEntityCaptor.capture());
        assertThat(documentEntityCaptor.getValue().getTitle()).isEqualTo("Wheat Guide");
    }

    @Test
    @DisplayName("ingestFile falls back to filename when title is blank")
    void ingestFile_blankTitle_usesOriginalFilename() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "soil-health-card.pdf",
                "application/pdf",
                "dummy-content".getBytes(StandardCharsets.UTF_8)
        );
        when(ingestionPipeline.extractDocuments(file)).thenReturn(List.of(new Document("Lime soil if pH < 6.0")));
        when(documentRepository.save(any(AgriculturalDocument.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(ingestionPipeline.chunkAndStore(any(), any(), eq(null))).thenReturn(1);

        KnowledgeService.IngestResult result = knowledgeService.ingestFile(
                file, "   ", "soil-health", "GoI", null);

        assertThat(result.document().getTitle()).isEqualTo("soil-health-card.pdf");
    }

    @Test
    @DisplayName("ingestText persists document and calls ingestPlainText")
    void ingestText_happyPath_persistsAndIngests() {
        AgriculturalDocument saved = new AgriculturalDocument(
                "Drip Irrigation", "Cotton needs 600-700 mm water.", "irrigation", "TNAU");
        when(documentRepository.save(any(AgriculturalDocument.class))).thenReturn(saved);
        when(ingestionPipeline.ingestPlainText(saved, null)).thenReturn(1);

        KnowledgeService.IngestResult result = knowledgeService.ingestText(
                "  Drip Irrigation  ", "Cotton needs 600-700 mm water.", "irrigation", "TNAU", null);

        assertThat(result.chunksStored()).isEqualTo(1);
        verify(documentRepository).save(documentEntityCaptor.capture());
        assertThat(documentEntityCaptor.getValue().getTitle()).isEqualTo("Drip Irrigation");
    }

    @Test
    @DisplayName("retrieveCitations maps Spring AI Documents into SourceCitationDTOs")
    void retrieveCitations_happyPath_mapsMetadataAndScore() {
        String longText = "A".repeat(250);
        Document aiDoc = Document.builder()
                .id("vec-1")
                .text(longText)
                .metadata(Map.of(
                        "title", "Wheat Rust Control",
                        "source", "ICAR Guide",
                        "category", "pest-control",
                        "page", 12,
                        "chunkId", "7-chunk-0",
                        "sourceUrl", "https://icar.org.in/wheat"
                ))
                .score(0.89)
                .build();

        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(aiDoc));

        List<SourceCitationDTO> citations = knowledgeService.retrieveCitations("wheat rust", 3, 0.5);

        assertThat(citations).hasSize(1);
        SourceCitationDTO citation = citations.get(0);
        assertThat(citation.getTitle()).isEqualTo("Wheat Rust Control");
        assertThat(citation.getSource()).isEqualTo("ICAR Guide");
        assertThat(citation.getPage()).isEqualTo(12);
        assertThat(citation.getChunkId()).isEqualTo("7-chunk-0");
        assertThat(citation.getSourceUrl()).isEqualTo("https://icar.org.in/wheat");
        assertThat(citation.getScore()).isEqualTo(0.89);
        assertThat(citation.getExcerpt()).hasSize(220).endsWith("...");

        verify(vectorStore).similaritySearch(searchRequestCaptor.capture());
        assertThat(searchRequestCaptor.getValue().getTopK()).isEqualTo(3);
        assertThat(searchRequestCaptor.getValue().getSimilarityThreshold()).isEqualTo(0.5);
    }

    @Test
    @DisplayName("retrieveCitations returns empty list when VectorStore finds no matches")
    void retrieveCitations_emptyResults_returnsEmptyList() {
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());

        List<SourceCitationDTO> citations = knowledgeService.retrieveCitations("unknown crop", 4, 0.3);

        assertThat(citations).isEmpty();
    }

    @Test
    @DisplayName("retrieveRelevantDocuments applies defaults when topK or threshold is invalid")
    void retrieveRelevantDocuments_invalidTopKAndThreshold_usesDefaults() {
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());

        knowledgeService.retrieveRelevantDocuments("paddy blast", 0, 1.5);

        verify(vectorStore).similaritySearch(searchRequestCaptor.capture());
        assertThat(searchRequestCaptor.getValue().getTopK()).isEqualTo(KnowledgeServiceImpl.DEFAULT_TOP_K);
        assertThat(searchRequestCaptor.getValue().getSimilarityThreshold())
                .isEqualTo(KnowledgeServiceImpl.DEFAULT_SIMILARITY_THRESHOLD);
    }
}
```

### 6. How to Verify
```bash
cd backend
./mvnw test -Dtest=KnowledgeServiceTest
```
Expected: `Tests run: 6, Failures: 0, Errors: 0, Skipped: 0`.

### 7. Definition of Done Checklist
- [ ] `KnowledgeServiceTest.java` created under `backend/src/test/java/com/example/krishivaanibackend/service/`.
- [ ] Covers file ingestion, text ingestion, citation mapping, empty vector store results, and default parameter fallback.
- [ ] Uses `@ExtendWith(MockitoExtension.class)` with zero Spring context startup (`< 1s` execution).
- [ ] `./mvnw test -Dtest=KnowledgeServiceTest` passes 100%.

### 8. Common Mistakes & Gotchas
- **Spring AI `Document.builder()` in tests:** In Spring AI `2.0.1`, use `Document.builder().id(...).text(...).metadata(...).score(0.89).build()` to set `score`; `new Document(text, metadata)` leaves `score` as `null`.
- **Static imports:** In `QuestionServiceTest.java` (existing repo), notice an unused Kotlin-test import slipped in—keep imports clean (`org.assertj.core.api.Assertions.*` and `org.mockito.Mockito.*`).

---

## KV-059 (Medium, 2 SP): Write Mockito Tests for Error Handling and Exceptions

### 1. Goal
Verify that `DocumentIngestionPipeline` and `KnowledgeServiceImpl` fail predictably and safely on invalid/empty files, blank inputs, embedding provider failures, and PgVector store errors—without leaving partial calls or swallowing critical exceptions.

### 2. Prerequisites and Dependencies
- **KV-056** and **KV-057** implemented (`DocumentIngestionPipeline`, `KnowledgeServiceImpl`, `KnowledgeIngestionException`).

### 3. Files to Create or Modify
- **Create:** `backend/src/test/java/com/example/krishivaanibackend/service/KnowledgeServiceErrorHandlingTest.java`

### 4. Step-by-Step Instructions
1. Create `KnowledgeServiceErrorHandlingTest` using `@ExtendWith(MockitoExtension.class)`.
2. Test `KnowledgeServiceImpl` error scenarios using `assertThrows`, `doThrow`, `verify`, `verifyNoInteractions`, and `ArgumentCaptor`:
   - Null or empty `MultipartFile` -> throws `KnowledgeIngestionException`, `verifyNoInteractions(documentRepository, ingestionPipeline, vectorStore)`.
   - Blank `title` or blank `content` in `ingestText` -> throws `KnowledgeIngestionException`, `verifyNoInteractions(documentRepository, ingestionPipeline)`.
   - Invalid/corrupted file during `extractDocuments` (`KnowledgeIngestionException` thrown by `ingestionPipeline`) -> propagates `KnowledgeIngestionException` and `verifyNoInteractions(documentRepository)`.
   - Embedding / `VectorStore` failure in `chunkAndStore` -> propagates `KnowledgeIngestionException`.
   - `VectorStore.similaritySearch(...)` throwing `RuntimeException` -> propagates exception cleanly.
   - Null or blank search query -> throws `IllegalArgumentException`, `verifyNoInteractions(vectorStore)`.
3. Test `DocumentIngestionPipeline` directly with a `@Mock VectorStore`:
   - `doThrow(new RuntimeException("PgVector timeout")).when(vectorStore).add(any())` -> throws `KnowledgeIngestionException` wrapping the cause, and capture the chunks passed to `vectorStore.add(...)` with `ArgumentCaptor<List<Document>>` to verify metadata was attached before the failure.

### 5. Reference Code

#### `backend/src/test/java/com/example/krishivaanibackend/service/KnowledgeServiceErrorHandlingTest.java`
```java
package com.example.krishivaanibackend.service;

import com.example.krishivaanibackend.entity.AgriculturalDocument;
import com.example.krishivaanibackend.exception.KnowledgeIngestionException;
import com.example.krishivaanibackend.repository.AgriculturalDocumentRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class KnowledgeServiceErrorHandlingTest {

    @Mock
    private AgriculturalDocumentRepository documentRepository;

    @Mock
    private DocumentIngestionPipeline ingestionPipeline;

    @Mock
    private VectorStore vectorStore;

    @InjectMocks
    private KnowledgeServiceImpl knowledgeService;

    @Captor
    private ArgumentCaptor<List<Document>> chunksCaptor;

    @Test
    @DisplayName("ingestFile with null file throws KnowledgeIngestionException and performs no DB/vector calls")
    void ingestFile_nullFile_throwsAndHasNoInteractions() {
        KnowledgeIngestionException ex = assertThrows(
                KnowledgeIngestionException.class,
                () -> knowledgeService.ingestFile(null, "Title", "soil-health", "ICAR", null)
        );

        assertThat(ex.getMessage()).contains("null or empty");
        verifyNoInteractions(documentRepository, ingestionPipeline, vectorStore);
    }

    @Test
    @DisplayName("ingestFile with empty file throws KnowledgeIngestionException and performs no DB/vector calls")
    void ingestFile_emptyFile_throwsAndHasNoInteractions() {
        MockMultipartFile emptyFile = new MockMultipartFile("file", "empty.txt", "text/plain", new byte[0]);

        assertThrows(
                KnowledgeIngestionException.class,
                () -> knowledgeService.ingestFile(emptyFile, "Title", "soil-health", "ICAR", null)
        );

        verifyNoInteractions(documentRepository, ingestionPipeline, vectorStore);
    }

    @Test
    @DisplayName("ingestFile stops before DB save when file extraction fails")
    void ingestFile_extractionFailure_skipsDatabaseSave() {
        MockMultipartFile corruptPdf = new MockMultipartFile(
                "file", "corrupt.pdf", "application/pdf", "bad-bytes".getBytes(StandardCharsets.UTF_8));
        when(ingestionPipeline.extractDocuments(corruptPdf))
                .thenThrow(new KnowledgeIngestionException("Corrupt PDF stream"));

        KnowledgeIngestionException ex = assertThrows(
                KnowledgeIngestionException.class,
                () -> knowledgeService.ingestFile(corruptPdf, "Corrupt Doc", "pest-control", "ICAR", null)
        );

        assertThat(ex.getMessage()).contains("Corrupt PDF");
        verify(ingestionPipeline).extractDocuments(corruptPdf);
        verifyNoInteractions(documentRepository, vectorStore);
    }

    @Test
    @DisplayName("ingestText with blank title or content throws without hitting repository or pipeline")
    void ingestText_blankInput_throwsWithoutInteractions() {
        assertThrows(
                KnowledgeIngestionException.class,
                () -> knowledgeService.ingestText("  ", "Valid content", "irrigation", "TNAU", null)
        );
        assertThrows(
                KnowledgeIngestionException.class,
                () -> knowledgeService.ingestText("Valid Title", "", "irrigation", "TNAU", null)
        );

        verifyNoInteractions(documentRepository, ingestionPipeline, vectorStore);
    }

    @Test
    @DisplayName("ingestText propagates embedding/vector-store failure from pipeline")
    void ingestText_embeddingFailure_throwsKnowledgeIngestionException() {
        AgriculturalDocument saved = new AgriculturalDocument("Title", "Body content", "soil-health", "ICAR");
        when(documentRepository.save(any(AgriculturalDocument.class))).thenReturn(saved);
        doThrow(new KnowledgeIngestionException("Gemini embedding 429 rate limit"))
                .when(ingestionPipeline).ingestPlainText(saved, null);

        KnowledgeIngestionException ex = assertThrows(
                KnowledgeIngestionException.class,
                () -> knowledgeService.ingestText("Title", "Body content", "soil-health", "ICAR", null)
        );

        assertThat(ex.getMessage()).contains("rate limit");
        verify(documentRepository).save(any(AgriculturalDocument.class));
        verify(ingestionPipeline).ingestPlainText(saved, null);
    }

    @Test
    @DisplayName("retrieveCitations rejects null or blank query with IllegalArgumentException")
    void retrieveCitations_nullOrBlankQuery_throwsAndSkipsVectorStore() {
        assertThrows(IllegalArgumentException.class, () -> knowledgeService.retrieveCitations(null, 4, 0.3));
        assertThrows(IllegalArgumentException.class, () -> knowledgeService.retrieveCitations("   ", 4, 0.3));

        verifyNoInteractions(vectorStore);
    }

    @Test
    @DisplayName("retrieveCitations propagates VectorStore runtime failure")
    void retrieveCitations_vectorStoreFailure_propagatesException() {
        when(vectorStore.similaritySearch(any(SearchRequest.class)))
                .thenThrow(new RuntimeException("PgVector connection refused"));

        RuntimeException ex = assertThrows(
                RuntimeException.class,
                () -> knowledgeService.retrieveCitations("wheat rust", 4, 0.3)
        );

        assertThat(ex.getMessage()).contains("PgVector connection refused");
    }

    @Test
    @DisplayName("DocumentIngestionPipeline wraps VectorStore.add failures and preserves metadata on chunks")
    void pipeline_vectorStoreAddFails_wrapsExceptionAndCapturesChunks() {
        VectorStore mockStore = mock(VectorStore.class);
        DocumentIngestionPipeline realPipeline = new DocumentIngestionPipeline(mockStore, 500, 200, 20, 500);

        AgriculturalDocument entity = new AgriculturalDocument(
                "Soil pH Guide",
                "Apply 2 tonnes lime per hectare when soil pH drops below 6.0.",
                "soil-health",
                "ICAR"
        );

        doThrow(new RuntimeException("PgVector write failed")).when(mockStore).add(anyList());

        KnowledgeIngestionException ex = assertThrows(
                KnowledgeIngestionException.class,
                () -> realPipeline.ingestPlainText(entity, "https://icar.org.in/soil")
        );

        assertThat(ex.getCause()).hasMessage("PgVector write failed");
        verify(mockStore).add(chunksCaptor.capture());
        assertThat(chunksCaptor.getValue()).isNotEmpty();
        assertThat(chunksCaptor.getValue().get(0).getMetadata())
                .containsEntry("title", "Soil pH Guide")
                .containsEntry("source", "ICAR")
                .containsEntry("sourceUrl", "https://icar.org.in/soil");
    }

    @Test
    @DisplayName("DocumentIngestionPipeline wraps IOException from unreadable MultipartFile")
    void pipeline_ioExceptionDuringRead_throwsKnowledgeIngestionException() throws IOException {
        VectorStore mockStore = mock(VectorStore.class);
        DocumentIngestionPipeline realPipeline = new DocumentIngestionPipeline(mockStore, 500, 200, 20, 500);

        MultipartFile brokenFile = mock(MultipartFile.class);
        when(brokenFile.isEmpty()).thenReturn(false);
        when(brokenFile.getOriginalFilename()).thenReturn("broken.txt");
        when(brokenFile.getInputStream()).thenThrow(new IOException("Disk read error"));

        KnowledgeIngestionException ex = assertThrows(
                KnowledgeIngestionException.class,
                () -> realPipeline.extractDocuments(brokenFile)
        );

        assertThat(ex.getMessage()).contains("Failed to read uploaded file");
        assertThat(ex.getCause()).isInstanceOf(IOException.class);
        verifyNoInteractions(mockStore);
    }
}
```

### 6. How to Verify
```bash
cd backend
./mvnw test -Dtest=KnowledgeServiceErrorHandlingTest
./mvnw test
```
Expected: All tests in `KnowledgeServiceErrorHandlingTest` and the full backend test suite pass with 0 failures and 0 errors.

### 7. Definition of Done Checklist
- [ ] `KnowledgeServiceErrorHandlingTest.java` created.
- [ ] Tests cover: null/empty file, unreadable `IOException` file, blank title/content, embedding failure, `VectorStore.similaritySearch` failure, `VectorStore.add` failure, and null/blank query.
- [ ] Uses `assertThrows`, `doThrow`, `verify`, `verifyNoInteractions`, and `ArgumentCaptor`.
- [ ] Full backend test suite (`./mvnw test`) passes.

### 8. Common Mistakes & Gotchas
- **`doThrow` vs `when(...).thenThrow(...)`:** `VectorStore.add(List<Document>)` returns `void`, so you **must** use `doThrow(...).when(vectorStore).add(anyList())`—`when(vectorStore.add(...))` will not compile.
- **`Mockito.verifyNoInteractions` strictness:** Make sure no stubbing happens before an early validation return if you assert `verifyNoInteractions`, otherwise Mockito's strict stubbing (`@ExtendWith(MockitoExtension.class)`) will flag `UnnecessaryStubbingException`.

---

## KV-061 (Medium, 3 SP): Implement Source/Citation Card Component (React)

### 1. Goal
Build accessible `SourceCard` and `SourceList` React components styled to match KrishiVaani AI's green chat UI, gracefully handling optional metadata (missing `page` or `sourceUrl`), and integrate them into `Message.jsx` and `Chat.jsx` to display RAG citations under assistant replies.

### 2. Prerequisites and Dependencies
- **KV-057** backend update returning `sources: [...]` inside `data.data` on `POST /api/v1/chat/message` (if testing before KV-057 is live, test with a fallback mock `sources` array in `Chat.jsx` temporarily).
- Existing frontend files: `frontend/src/components/Chat.jsx`, `frontend/src/components/Message.jsx`, `frontend/src/components/Chat.css`.

### 3. Files to Create or Modify
- **Create:** `frontend/src/components/SourceCard.jsx`
- **Create:** `frontend/src/components/SourceList.jsx`
- **Create:** `frontend/src/components/SourceCard.css`
- **Modify:** `frontend/src/components/Message.jsx`
- **Modify:** `frontend/src/components/Chat.jsx`

### 4. Step-by-Step Instructions
1. Create `SourceCard.css` using KrishiVaani's existing palette (`#173d2d`, `#247344`, `#f6f8f5`, `#e6ebe5`, `#647168`) and `.kv-*` naming convention (matching `ErrorState.css`).
2. Create `SourceCard.jsx`:
   - Accepts a `source` object (`title`, `source`, `category`, `page`, `chunkId`, `sourceUrl`, `excerpt`, `score`) and 1-based `index`.
   - Displays a citation badge (`[1]`), title, source/publisher, optional category pill, optional `Page X` badge (omitted if `page == null`), optional match percentage (`score`), expandable or compact excerpt, and either an external `<a href={sourceUrl} target="_blank" rel="noopener noreferrer">` link or a non-link label when `sourceUrl` is missing.
3. Create `SourceList.jsx`:
   - Accepts `sources` array; returns `null` when empty/missing.
   - Renders a collapsible or clean `<section className="kv-sources" aria-label="Cited agricultural sources">` wrapper with a count header and `<ol>` list of `SourceCard` items.
4. Update `Message.jsx` to render `<SourceList sources={message.sources} />` only for assistant messages (`!isUser`) below `.message-bubble`.
5. Update `Chat.jsx` inside `sendMessage` to read `const sources = Array.isArray(data.data?.sources) ? data.data.sources : [];` and attach `sources` to the assistant message object.

### 5. Reference Code

#### `frontend/src/components/SourceCard.css`
```css
.kv-sources {
  margin-top: 10px;
  padding: 10px 12px;
  background: #f6f8f5;
  border: 1px solid #dfe7df;
  border-radius: 12px;
}

.kv-sources-toggle {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
  padding: 0;
  border: none;
  background: transparent;
  color: #245638;
  font-size: 12px;
  font-weight: 700;
  cursor: pointer;
  text-align: left;
}

.kv-sources-list {
  list-style: none;
  margin: 10px 0 0;
  padding: 0;
  display: grid;
  gap: 8px;
}

.kv-source-card {
  padding: 10px 12px;
  background: #ffffff;
  border: 1px solid #e6ebe5;
  border-left: 3px solid #247344;
  border-radius: 8px;
}

.kv-source-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 8px;
}

.kv-source-title-row {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}

.kv-source-index {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 20px;
  height: 20px;
  padding: 0 5px;
  border-radius: 6px;
  background: #dcebdc;
  color: #173d2d;
  font-size: 11px;
  font-weight: 700;
}

.kv-source-title {
  margin: 0;
  font-size: 13px;
  font-weight: 700;
  color: #173d2d;
  overflow-wrap: anywhere;
}

.kv-source-score {
  flex-shrink: 0;
  font-size: 11px;
  font-weight: 600;
  color: #247344;
  background: #eaf4ec;
  padding: 2px 6px;
  border-radius: 999px;
}

.kv-source-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 6px;
  font-size: 11px;
  color: #647168;
}

.kv-source-badge {
  background: #f1f5f1;
  border: 1px solid #e1e8e1;
  border-radius: 6px;
  padding: 1px 6px;
}

.kv-source-excerpt {
  margin: 7px 0 0;
  font-size: 12px;
  line-height: 1.45;
  color: #3b4a40;
}

.kv-source-link {
  display: inline-block;
  margin-top: 6px;
  font-size: 12px;
  font-weight: 600;
  color: #247344;
  text-decoration: none;
}

.kv-source-link:hover,
.kv-source-link:focus-visible {
  text-decoration: underline;
  outline: 2px solid #247344;
  outline-offset: 2px;
  border-radius: 4px;
}
```

#### `frontend/src/components/SourceCard.jsx`
```jsx
import './SourceCard.css';

function isSafeHttpUrl(url) {
  if (typeof url !== 'string' || !url.trim()) return false;
  try {
    const parsed = new URL(url.trim());
    return parsed.protocol === 'http:' || parsed.protocol === 'https:';
  } catch {
    return false;
  }
}

function SourceCard({ item, index }) {
  if (!item) return null;

  const title = item.title || 'Agricultural Reference';
  const publisher = item.source || 'KrishiVaani Knowledge Base';
  const hasPage = item.page !== null && item.page !== undefined && item.page !== '';
  const hasValidUrl = isSafeHttpUrl(item.sourceUrl);
  const matchPercent =
    typeof item.score === 'number' && !Number.isNaN(item.score)
      ? Math.round(item.score * 100)
      : null;

  return (
    <article className="kv-source-card" aria-label={`Source ${index}: ${title}`}>
      <div className="kv-source-header">
        <div className="kv-source-title-row">
          <span className="kv-source-index" aria-hidden="true">
            {index}
          </span>
          <h4 className="kv-source-title">{title}</h4>
        </div>

        {matchPercent !== null && (
          <span className="kv-source-score" title="Vector similarity score">
            {matchPercent}% match
          </span>
        )}
      </div>

      <div className="kv-source-meta">
        <span>{publisher}</span>
        {item.category && <span className="kv-source-badge">{item.category}</span>}
        {hasPage && <span className="kv-source-badge">Page {item.page}</span>}
      </div>

      {item.excerpt && <p className="kv-source-excerpt">{item.excerpt}</p>}

      {hasValidUrl && (
        <a
          className="kv-source-link"
          href={item.sourceUrl.trim()}
          target="_blank"
          rel="noopener noreferrer"
        >
          View original source ↗
        </a>
      )}
    </article>
  );
}

export default SourceCard;
```

#### `frontend/src/components/SourceList.jsx`
```jsx
import { useState } from 'react';
import SourceCard from './SourceCard';
import './SourceCard.css';

function SourceList({ sources }) {
  const [expanded, setExpanded] = useState(true);

  if (!Array.isArray(sources) || sources.length === 0) {
    return null;
  }

  return (
    <section className="kv-sources" aria-label="Cited agricultural sources">
      <button
        type="button"
        className="kv-sources-toggle"
        aria-expanded={expanded}
        onClick={() => setExpanded((prev) => !prev)}
      >
        <span>Sources ({sources.length})</span>
        <span aria-hidden="true">{expanded ? '▾' : '▸'}</span>
      </button>

      {expanded && (
        <ol className="kv-sources-list">
          {sources.map((item, idx) => (
            <li key={item.chunkId || `${item.title || 'src'}-${idx}`}>
              <SourceCard item={item} index={idx + 1} />
            </li>
          ))}
        </ol>
      )}
    </section>
  );
}

export default SourceList;
```

#### Updates to `frontend/src/components/Message.jsx`
```jsx
import SourceList from './SourceList';
// ...keep existing renderInline and formatMessage functions...

function Message({ message }) {
  const isUser = message.role === 'user';

  return (
    <div className={`chat-message ${isUser ? 'user-message' : 'assistant-message'}`}>
      <div className="message-avatar">
        {isUser ? 'You' : 'KV'}
      </div>

      <div className="message-content">
        <div className="message-sender">
          {isUser ? 'You' : 'KrishiVaani AI'}
        </div>

        <div className="message-bubble">
          {formatMessage(message.content)}
        </div>

        {!isUser && <SourceList sources={message.sources} />}

        {message.time && (
          <small className="message-time">{message.time}</small>
        )}
      </div>
    </div>
  );
}

export default Message;
```

#### Updates to `frontend/src/components/Chat.jsx` (inside `sendMessage`)
```javascript
      const sources = Array.isArray(data.data?.sources) ? data.data.sources : [];

      setMessages((previous) => [
        ...previous,
        {
          id: Date.now() + 1,
          role: 'assistant',
          content: answer,
          sources,
          time: new Date().toLocaleTimeString([], {
            hour: '2-digit',
            minute: '2-digit',
          }),
        },
      ]);
```

### 6. How to Verify
```bash
cd frontend
npm run lint
npm run build
npm run dev
```
1. Open `http://localhost:5173` and ask a farming question (e.g., `"How do I control wheat rust?"`).
2. Confirm the assistant bubble renders followed by a collapsible `Sources (N)` card panel.
3. Test edge cases:
   - Source without `page` -> `Page X` badge is omitted cleanly.
   - Source without `sourceUrl` (or invalid URL) -> `View original source` link is omitted cleanly.
   - Welcome message / empty `sources: []` -> no empty `Sources` box rendered.

### 7. Definition of Done Checklist
- [ ] `SourceCard.jsx`, `SourceList.jsx`, and `SourceCard.css` created under `frontend/src/components/`.
- [ ] `Message.jsx` and `Chat.jsx` updated to pass and render `message.sources`.
- [ ] Handles missing `page`, missing `sourceUrl`, missing `score`, and empty `sources` without errors.
- [ ] Accessible markup (`<section aria-label>`, `<button aria-expanded>`, `<ol>`, `rel="noopener noreferrer"`).
- [ ] `npm run lint` and `npm run build` pass cleanly, and citations are verified visually in the browser.

### 8. Common Mistakes & Gotchas
- **React 19 / Vite ESLint rules:** Notice `frontend/package.json` uses `eslint-plugin-react-hooks` `^7.1.1`. Avoid calling `setState` conditionally or mutating props, and keep `useState` at the top of `SourceList` before the `if (!sources?.length) return null;` guard (hooks cannot be called after an early `return`).
- **XSS from untrusted `sourceUrl`:** Never pass raw metadata strings directly into `<a href={item.sourceUrl}>` without validating `http:` / `https:` (e.g., blocking `javascript:` URLs).
- **Bootstrap CSS conflicts:** `bootstrap` is installed in `frontend/package.json`; prefix all citation classes with `.kv-source*` so Bootstrap utility classes don't override margins or borders.

---

## 4. Combined Postman / cURL Verification Checklist

Run these against `http://localhost:8080` with PostgreSQL + PgVector + Groq + Gemini keys configured:

- [ ] **1. Login for JWT:**
  ```bash
  curl -X POST http://localhost:8080/api/auth/login \
    -H "Content-Type: application/json" \
    -d '{"email":"test1@example.com","password":"password123"}'
  ```
- [ ] **2. Multipart File Upload (`KV-056` + `KV-057`):**
  ```bash
  curl -X POST http://localhost:8080/api/v1/knowledge/upload \
    -H "Authorization: Bearer <TOKEN>" \
    -F "file=@docs/agricultural_sources/raw/ICAR/English/sample.pdf" \
    -F "title=ICAR Sample Guide" \
    -F "category=pest-control" \
    -F "source=ICAR"
  ```
  Expect `201 Created` with `chunksStored >= 1`.
- [ ] **3. Semantic Search (`KV-057`):**
  ```bash
  curl "http://localhost:8080/api/v1/knowledge/search?query=wheat%20rust&topK=4&threshold=0.3" \
    -H "Authorization: Bearer <TOKEN>"
  ```
  Expect `200 OK` with `citations[]` containing `title`, `source`, `chunkId`, `excerpt`, `score`.
- [ ] **4. Chat with Citations (`KV-057` + `KV-061`):**
  ```bash
  curl -X POST http://localhost:8080/api/v1/chat/message \
    -H "Content-Type: application/json" \
    -d '{"content":"How to treat wheat rust?","language":"en"}'
  ```
  Expect `201 Created` with `data.answer` and `data.sources[]`.
- [ ] **5. Error Handling (`KV-059`):** Upload an empty file to `POST /api/v1/knowledge/upload` -> expect `422 Unprocessable Entity` (`ErrorResponseDTO`).

---

## 5. Final Week 3 Completion Checklist

- [ ] **KV-056:** `DocumentIngestionPipeline` reads TXT/PDF/DOCX, splits via `TokenTextSplitter.builder()`, attaches metadata, and writes to PgVector.
- [ ] **KV-057:** `KnowledgeService` + `KnowledgeController` + `ChatController` citation wiring work end-to-end.
- [ ] **KV-058:** `KnowledgeServiceTest` passes all happy-path, empty, and edge-case tests.
- [ ] **KV-059:** `KnowledgeServiceErrorHandlingTest` passes all exception/error-handling Mockito tests.
- [ ] **KV-061:** `SourceCard` + `SourceList` render citations cleanly in `Message.jsx` and pass `npm run lint` + `npm run build`.
- [ ] Full backend test suite (`./mvnw test`) passes with 0 failures and all Week 3 changes are committed and pushed on the feature branch / `main`.
