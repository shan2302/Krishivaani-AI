# Implement Document Upload REST Endpoint — Implementation Guide

| Metadata | Details |
| :--- | :--- |
| **Task Name** | Implement document upload REST endpoint |
| **Epic** | Backend & REST APIs (Week 3) |
| **Story Points** | 3 |
| **Priority** | Medium |
| **Assignee** | Shantanu |
| **Labels** | `backend`, `rest` |

---

## 1. Executive Summary & Objective

The objective of this task is to design, implement, and verify a REST API endpoint in the Spring Boot backend (`krishivaanibackend`) that allows uploading agricultural knowledge documents for the Retrieval-Augmented Generation (RAG) pipeline.

Specifically, `POST /api/v1/documents/upload` should:
- Validate incoming document payloads (`title`, `content`, `category`, `source`) using Jakarta Bean Validation.
- Persist the document to PostgreSQL (`agricultural_documents` table via `AgriculturalDocument` and `EmbeddingService`).
- Generate vector embeddings and upsert the document into PgVector (`agricultural_vectors` via `EmbeddingService.embedAndStore`).
- Handle embedding failures gracefully so the document record in PostgreSQL is preserved and can be re-ingested later via `POST /api/v1/ai/ingest`.
- Return `201 Created` wrapped in the project's standard `ApiResponse<DocumentResponseDTO>`.
- Be secured via JWT in `SecurityConfig` (already protected by `.anyRequest().authenticated()`), and verified with unit/MockMvc tests and live cURL/Postman tests.

---

## 2. Architecture & Request-Response Flow

```text
                      +-----------------------------------+
                      |   Admin / Client (Postman / App)  |
                      +-----------------+-----------------+
                                        |
                                        | POST /api/v1/documents/upload
                                        | Authorization: Bearer <jwt_token>
                                        | Body: { "title", "content", "category", "source" }
                                        v
                      +-----------------------------------+
                      |          SecurityConfig           |
                      |    (JwtAuthenticationFilter)      |
                      +-----------------+-----------------+
                                        |
                                        v
                      +-----------------------------------+
                      |        DocumentController         |
                      |   (@RestController, @Valid DTO)   |
                      +-----------------+-----------------+
                                        |
                                        v
                      +-----------------------------------+
                      |          DocumentService          |
                      +--------+-----------------+--------+
                               |                 |
         1. Save entity        |                 | 2. Embed & store (best-effort)
                               v                 v
                      +------------------+   +-----------------------+
                      | EmbeddingService |   |   EmbeddingService    |
                      | saveDocument()   |   |   embedAndStore()     |
                      +--------+---------+   +-----------+-----------+
                               |                         |
                               v                         v
                      +------------------+   +-----------------------+
                      |  PostgreSQL DB   |   |   PgVector + Gemini   |
                      | (agricultural_   |   | (agricultural_vectors)|
                      |  documents)      |   |                       |
                      +------------------+   +-----------------------+
                                        |
                                        v
                      +-----------------------------------+
                      | Response: 201 CREATED             |
                      | ApiResponse<DocumentResponseDTO>  |
                      +-----------------------------------+
```

---

## 3. Existing Code You Reuse

Before writing new classes, verify these existing components in the repository:
- Entity: `backend/src/main/java/com/example/krishivaanibackend/entity/AgriculturalDocument.java`
  - Fields: `id`, `title` (max 500, non-null), `content` (`TEXT`, non-null), `category` (max 100), `source` (max 500), `createdAt`.
- Repository: `backend/src/main/java/com/example/krishivaanibackend/repository/AgriculturalDocumentRepository.java`
- Service: `backend/src/main/java/com/example/krishivaanibackend/service/EmbeddingService.java`
  - `saveDocument(String title, String content, String category, String source)`
  - `embedAndStore(AgriculturalDocument doc)`
- Response Wrapper: `backend/src/main/java/com/example/krishivaanibackend/dto/ApiResponse.java`
- Global Error Handler: `backend/src/main/java/com/example/krishivaanibackend/exception/GlobalExceptionHandler.java`

---

## 4. Step-by-Step Implementation

### Step 1: Verify `backend/pom.xml` Test Dependencies

Ensure `spring-boot-starter-test` is present in `backend/pom.xml` alongside `spring-boot-starter-webmvc-test` so JUnit 5, Mockito, AssertJ, and `@WebMvcTest` work cleanly:

```xml
        <!-- Testing (JUnit 5 + Mockito + MockMvc + @WebMvcTest) -->
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-test</artifactId>
            <scope>test</scope>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-webmvc-test</artifactId>
            <scope>test</scope>
        </dependency>
```

---

### Step 2: Create the Request & Response DTOs

#### 2.1 Create `DocumentUploadRequestDTO.java`
File path: `backend/src/main/java/com/example/krishivaanibackend/dto/DocumentUploadRequestDTO.java`

```java
package com.example.krishivaanibackend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class DocumentUploadRequestDTO {

    @NotBlank(message = "Title must not be blank")
    @Size(max = 500, message = "Title must not exceed 500 characters")
    private String title;

    @NotBlank(message = "Content must not be blank")
    private String content;

    @Size(max = 100, message = "Category must not exceed 100 characters")
    private String category; // e.g. "pest-control", "soil-health", "irrigation"

    @Size(max = 500, message = "Source must not exceed 500 characters")
    private String source; // e.g. "ICAR Wheat Disease Management Guide"

    public DocumentUploadRequestDTO() {}

    public DocumentUploadRequestDTO(String title, String content, String category, String source) {
        this.title = title;
        this.content = content;
        this.category = category;
        this.source = source;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }
}
```

#### 2.2 Create `DocumentResponseDTO.java`
File path: `backend/src/main/java/com/example/krishivaanibackend/dto/DocumentResponseDTO.java`

```java
package com.example.krishivaanibackend.dto;

import com.example.krishivaanibackend.entity.AgriculturalDocument;

import java.time.LocalDateTime;

public class DocumentResponseDTO {

    private Long id;
    private String title;
    private String category;
    private String source;
    private int contentLength; // character count - avoids echoing large content in response
    private LocalDateTime createdAt;
    private boolean embeddingStored; // true if PgVector upsert succeeded

    public static DocumentResponseDTO from(AgriculturalDocument doc, boolean embeddingStored) {
        DocumentResponseDTO dto = new DocumentResponseDTO();
        dto.id = doc.getId();
        dto.title = doc.getTitle();
        dto.category = doc.getCategory();
        dto.source = doc.getSource();
        dto.contentLength = doc.getContent() != null ? doc.getContent().length() : 0;
        dto.createdAt = doc.getCreatedAt();
        dto.embeddingStored = embeddingStored;
        return dto;
    }

    public Long getId() { return id; }
    public String getTitle() { return title; }
    public String getCategory() { return category; }
    public String getSource() { return source; }
    public int getContentLength() { return contentLength; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public boolean isEmbeddingStored() { return embeddingStored; }
}
```

---

### Step 3: Implement `DocumentService.java`

File path: `backend/src/main/java/com/example/krishivaanibackend/service/DocumentService.java`

> **Important Transaction Note:** Do **not** wrap `uploadDocument(...)` in `@Transactional` together with `embeddingService.embedAndStore(saved)`. Because `EmbeddingService` is `@Transactional` at the class level, an uncaught `RuntimeException` inside `embedAndStore` would mark a shared outer transaction as `rollbackOnly` and cause an `UnexpectedRollbackException`—rolling back the PostgreSQL save even though you caught the exception! Keeping `uploadDocument` non-transactional lets `embeddingService.saveDocument(...)` commit independently before attempting `embedAndStore(...)`.

```java
package com.example.krishivaanibackend.service;

import com.example.krishivaanibackend.entity.AgriculturalDocument;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class DocumentService {

    private static final Logger log = LoggerFactory.getLogger(DocumentService.class);

    private final EmbeddingService embeddingService;

    public DocumentService(EmbeddingService embeddingService) {
        this.embeddingService = embeddingService;
    }

    /**
     * Persists a new agricultural document to PostgreSQL and attempts to embed it into PgVector.
     * If embedding fails, the DB record is still retained and can be re-ingested via /api/v1/ai/ingest.
     *
     * @return DocumentUploadResult containing the saved entity and embedding status flag.
     */
    public DocumentUploadResult uploadDocument(String title, String content, String category, String source) {
        // 1. Persist to PostgreSQL (commits via EmbeddingService.saveDocument)
        AgriculturalDocument saved = embeddingService.saveDocument(title, content, category, source);
        log.info("Document saved to DB: id={}, title={}", saved.getId(), saved.getTitle());

        // 2. Embed into PgVector (non-fatal if it fails)
        boolean embeddingOk = false;
        try {
            embeddingService.embedAndStore(saved);
            embeddingOk = true;
            log.info("Document embedded into PgVector: id={}", saved.getId());
        } catch (Exception e) {
            log.error("PgVector embedding failed for doc id={}: {}", saved.getId(), e.getMessage(), e);
        }

        return new DocumentUploadResult(saved, embeddingOk);
    }

    public record DocumentUploadResult(AgriculturalDocument document, boolean embeddingSuccess) {}
}
```

---

### Step 4: Implement `DocumentController.java`

File path: `backend/src/main/java/com/example/krishivaanibackend/Controller/DocumentController.java`

```java
package com.example.krishivaanibackend.Controller;

import com.example.krishivaanibackend.dto.ApiResponse;
import com.example.krishivaanibackend.dto.DocumentResponseDTO;
import com.example.krishivaanibackend.dto.DocumentUploadRequestDTO;
import com.example.krishivaanibackend.service.DocumentService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/documents")
public class DocumentController {

    private static final Logger log = LoggerFactory.getLogger(DocumentController.class);

    private final DocumentService documentService;

    public DocumentController(DocumentService documentService) {
        this.documentService = documentService;
    }

    /**
     * POST /api/v1/documents/upload
     *
     * Uploads a new agricultural knowledge document:
     * - Persists to PostgreSQL (agricultural_documents table)
     * - Embeds into PgVector for RAG retrieval
     *
     * @param request JSON body with title, content, category, source
     * @return 201 Created with ApiResponse<DocumentResponseDTO>
     */
    @PostMapping("/upload")
    public ResponseEntity<ApiResponse<DocumentResponseDTO>> uploadDocument(
            @Valid @RequestBody DocumentUploadRequestDTO request
    ) {
        log.info("Document upload request received: title={}, category={}", request.getTitle(), request.getCategory());

        DocumentService.DocumentUploadResult result = documentService.uploadDocument(
                request.getTitle(),
                request.getContent(),
                request.getCategory(),
                request.getSource()
        );

        DocumentResponseDTO responseDTO = DocumentResponseDTO.from(
                result.document(),
                result.embeddingSuccess()
        );

        String message = result.embeddingSuccess()
                ? "Document uploaded and embedded successfully."
                : "Document saved to DB but embedding failed. You can retry embedding via /api/v1/ai/ingest.";

        log.info("Document upload complete: id={}, embeddingOk={}", responseDTO.getId(), result.embeddingSuccess());

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.ok(responseDTO, message));
    }
}
```

---

### Step 5: Check `SecurityConfig.java`

Inspect `backend/src/main/java/com/example/krishivaanibackend/config/SecurityConfig.java`:

```java
.authorizeHttpRequests(auth -> auth
        .requestMatchers("/api/auth/**").permitAll()
        .requestMatchers("/api/v1/health/**").permitAll()
        .requestMatchers("/api/v1/ai/**").permitAll()
        .requestMatchers("/api/v1/chat/**").permitAll()
        .anyRequest().authenticated()
)
```

- Because `/api/v1/documents/**` is **not** listed under `.permitAll()`, it requires a valid JWT `Authorization: Bearer <token>` header (recommended for knowledge-base writes).
- If your team explicitly wants unauthenticated access during local testing, add `.requestMatchers("/api/v1/documents/**").permitAll()` before `.anyRequest().authenticated()`.

---

### Step 6: Write Unit Tests

#### 6.1 Controller Tests — `DocumentControllerTest.java`
File path: `backend/src/test/java/com/example/krishivaanibackend/Controller/DocumentControllerTest.java`

```java
package com.example.krishivaanibackend.Controller;

import com.example.krishivaanibackend.config.JwtAuthenicationFilter;
import com.example.krishivaanibackend.dto.DocumentUploadRequestDTO;
import com.example.krishivaanibackend.entity.AgriculturalDocument;
import com.example.krishivaanibackend.exception.GlobalExceptionHandler;
import com.example.krishivaanibackend.service.DocumentService;
import com.example.krishivaanibackend.service.JwtService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DocumentController.class)
@AutoConfigureMockMvc(addFilters = false) // bypass Spring Security filters in unit tests
@Import(GlobalExceptionHandler.class)
class DocumentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean
    private DocumentService documentService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private JwtAuthenicationFilter jwtAuthenicationFilter;

    @Test
    @DisplayName("POST /api/v1/documents/upload - Success with embedding returns 201 Created")
    void uploadDocument_returnsCreated() throws Exception {
        AgriculturalDocument fakeDoc = new AgriculturalDocument(
                "Test Doc", "Test content about farming", "soil-health", "Test Source");
        DocumentService.DocumentUploadResult fakeResult =
                new DocumentService.DocumentUploadResult(fakeDoc, true);

        when(documentService.uploadDocument(any(), any(), any(), any()))
                .thenReturn(fakeResult);

        DocumentUploadRequestDTO req = new DocumentUploadRequestDTO(
                "Test Doc", "Test content about farming", "soil-health", "Test Source");

        mockMvc.perform(post("/api/v1/documents/upload")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.title").value("Test Doc"))
                .andExpect(jsonPath("$.data.category").value("soil-health"))
                .andExpect(jsonPath("$.data.contentLength").value(26))
                .andExpect(jsonPath("$.data.embeddingStored").value(true))
                .andExpect(jsonPath("$.message").value("Document uploaded and embedded successfully."));
    }

    @Test
    @DisplayName("POST /api/v1/documents/upload - Embedding failure still returns 201 with fallback message")
    void uploadDocument_embeddingFails_stillReturnsCreated() throws Exception {
        AgriculturalDocument fakeDoc = new AgriculturalDocument(
                "Test Doc", "Test content about farming", "soil-health", "Test Source");
        DocumentService.DocumentUploadResult fakeResult =
                new DocumentService.DocumentUploadResult(fakeDoc, false);

        when(documentService.uploadDocument(any(), any(), any(), any()))
                .thenReturn(fakeResult);

        DocumentUploadRequestDTO req = new DocumentUploadRequestDTO(
                "Test Doc", "Test content about farming", "soil-health", "Test Source");

        mockMvc.perform(post("/api/v1/documents/upload")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.embeddingStored").value(false))
                .andExpect(jsonPath("$.message").value(
                        "Document saved to DB but embedding failed. You can retry embedding via /api/v1/ai/ingest."));
    }

    @Test
    @DisplayName("POST /api/v1/documents/upload - Blank title returns 400 Bad Request")
    void uploadDocument_blankTitle_returns400() throws Exception {
        DocumentUploadRequestDTO req = new DocumentUploadRequestDTO();
        req.setTitle("");
        req.setContent("Some content");

        mockMvc.perform(post("/api/v1/documents/upload")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"));

        verifyNoInteractions(documentService);
    }

    @Test
    @DisplayName("POST /api/v1/documents/upload - Blank content returns 400 Bad Request")
    void uploadDocument_blankContent_returns400() throws Exception {
        DocumentUploadRequestDTO req = new DocumentUploadRequestDTO();
        req.setTitle("Valid Title");
        req.setContent("   ");

        mockMvc.perform(post("/api/v1/documents/upload")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(documentService);
    }
}
```

#### 6.2 Service Tests — `DocumentServiceTest.java`
File path: `backend/src/test/java/com/example/krishivaanibackend/service/DocumentServiceTest.java`

```java
package com.example.krishivaanibackend.service;

import com.example.krishivaanibackend.entity.AgriculturalDocument;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DocumentServiceTest {

    @Mock
    private EmbeddingService embeddingService;

    private DocumentService documentService;

    @BeforeEach
    void setUp() {
        documentService = new DocumentService(embeddingService);
    }

    @Test
    void uploadDocument_whenEmbeddingSucceeds_returnsEmbeddingSuccessTrue() {
        AgriculturalDocument saved = new AgriculturalDocument(
                "Wheat Rust Control", "Spray Propiconazole 25 EC.", "pest-control", "ICAR");
        when(embeddingService.saveDocument("Wheat Rust Control", "Spray Propiconazole 25 EC.", "pest-control", "ICAR"))
                .thenReturn(saved);

        DocumentService.DocumentUploadResult result = documentService.uploadDocument(
                "Wheat Rust Control", "Spray Propiconazole 25 EC.", "pest-control", "ICAR");

        assertThat(result.document()).isSameAs(saved);
        assertThat(result.embeddingSuccess()).isTrue();
        verify(embeddingService).saveDocument("Wheat Rust Control", "Spray Propiconazole 25 EC.", "pest-control", "ICAR");
        verify(embeddingService).embedAndStore(saved);
    }

    @Test
    void uploadDocument_whenEmbeddingThrows_stillReturnsSavedDocWithEmbeddingSuccessFalse() {
        AgriculturalDocument saved = new AgriculturalDocument(
                "Wheat Rust Control", "Spray Propiconazole 25 EC.", "pest-control", "ICAR");
        when(embeddingService.saveDocument("Wheat Rust Control", "Spray Propiconazole 25 EC.", "pest-control", "ICAR"))
                .thenReturn(saved);
        doThrow(new RuntimeException("Embedding API timeout"))
                .when(embeddingService).embedAndStore(saved);

        DocumentService.DocumentUploadResult result = documentService.uploadDocument(
                "Wheat Rust Control", "Spray Propiconazole 25 EC.", "pest-control", "ICAR");

        assertThat(result.document()).isSameAs(saved);
        assertThat(result.embeddingSuccess()).isFalse();
        verify(embeddingService).saveDocument("Wheat Rust Control", "Spray Propiconazole 25 EC.", "pest-control", "ICAR");
        verify(embeddingService).embedAndStore(saved);
    }
}
```

---

## 5. Compilation & Automated Verification

Run these commands from `backend/` (use `.\mvnw.cmd` on Windows PowerShell or `./mvnw` on Git Bash/macOS/Linux):

```bash
# 1. Compile the backend
./mvnw clean compile

# 2. Run DocumentController and DocumentService tests
./mvnw test -Dtest=DocumentControllerTest,DocumentServiceTest

# 3. Run the entire backend test suite
./mvnw test
```

---

## 6. Manual Testing via cURL / Postman

Because `/api/v1/documents/**` requires JWT authentication in `SecurityConfig`:

### 6.1 Obtain a JWT Token
```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{
    "email": "test1@example.com",
    "password": "password123"
  }'
```

### 6.2 Upload a Document
```bash
curl -X POST http://localhost:8080/api/v1/documents/upload \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer <YOUR_JWT_TOKEN>" \
  -d '{
    "title": "Tomato Early Blight Management",
    "content": "Early blight caused by Alternaria solani can be managed by spraying Mancozeb 75 WP at 2 g/litre at 10-day intervals.",
    "category": "pest-control",
    "source": "ICAR Horticulture Advisory"
  }'
```

Expected `201 Created` response:
```json
{
  "success": true,
  "data": {
    "id": 5,
    "title": "Tomato Early Blight Management",
    "category": "pest-control",
    "source": "ICAR Horticulture Advisory",
    "contentLength": 122,
    "createdAt": "2026-12-10T18:00:00",
    "embeddingStored": true
  },
  "message": "Document uploaded and embedded successfully."
}
```

### 6.3 Test Validation Error (400 Bad Request)
```bash
curl -X POST http://localhost:8080/api/v1/documents/upload \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer <YOUR_JWT_TOKEN>" \
  -d '{
    "title": "",
    "content": "Missing title should return 400"
  }'
```

---

## 7. Definition of Done (DoD) Checklist

Before marking the Jira task as **DONE**:
- [ ] `DocumentUploadRequestDTO.java` and `DocumentResponseDTO.java` created with validation constraints.
- [ ] `DocumentService.java` implemented (without wrapping `saveDocument` + `embedAndStore` in a single `@Transactional` block so DB persistence survives embedding failures).
- [ ] `DocumentController.java` implemented with `POST /api/v1/documents/upload` returning `201 Created`.
- [ ] `SecurityConfig.java` verified (JWT-protected or explicitly permitted if required).
- [ ] `DocumentControllerTest.java` and `DocumentServiceTest.java` written and passing.
- [ ] Full backend test suite passes (`./mvnw test`).
- [ ] Live endpoint verified via Postman / cURL against PostgreSQL + PgVector.
- [ ] Changes committed and pushed to Git.
- [ ] Jira task marked as **DONE**.
