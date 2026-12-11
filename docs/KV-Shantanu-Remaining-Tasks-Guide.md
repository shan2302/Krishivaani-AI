# KrishiVaani AI — Shantanu's Remaining Tasks Guide (Weeks 4–8)

**Source:** [KrishiVaani AI — Project Board](https://krishivaani-jira-board.vercel.app/)  
**Assignee:** Shantanu · **DONE:** 31 tasks (111 SP) · **TO DO:** 37 tasks (143 SP)

---

## 1. Quick Audit of Your 31 `DONE` Tasks

All 31 `DONE` tasks (`KV-001`–`KV-077`) are implemented in the codebase, and **42/42 backend tests** + **frontend ESLint & Vite build** pass locally. One gap found and fixed during re-verification:
- **KV-030 (`backend/Dockerfile`):** `backend/mvnw` has file mode `100644` in Git; added `chmod +x mvnw` before `./mvnw dependency:go-offline` in `backend/Dockerfile` so Linux Docker builds do not fail with `Permission denied`.
- **Git Reminder:** Week 3 changes (`KV-055`–`KV-063`, `KV-041` Postman expansion, and `backend/Dockerfile`) are currently **uncommitted** in your local working tree on `main`. Commit and push them before starting Week 4.

---

## 2. Roadmap & Reality Check for the 37 `TO DO` Tasks

| Week | Tickets | Total SP | Already Partially Present in Repo |
| :--- | :--- | :---: | :--- |
| **Week 4** | `KV-078`, `KV-079`, `KV-080`, `KV-081`, `KV-083` | 21 SP | `KV-081` (`ChatControllerTest` exists), `KV-083` (`Chat.jsx` + `chatService.js` connected) |
| **Week 5** | `KV-091`, `KV-092`, `KV-093`, `KV-109`, `KV-112` | 19 SP | `KV-091` (`ChatRequestDTO.language` & `RagService` basic support exist) |
| **Week 6** | `KV-122`, `KV-123`, `KV-124`, `KV-125`, `KV-126`, `KV-127`, `KV-131`, `KV-132` | 36 SP | `KV-122` (`JwtAuthenicationFilter`), `KV-124` (`VoiceController` + stub `SpeechService`) |
| **Week 7** | `KV-139`, `KV-140`, `KV-141`, `KV-142`, `KV-144`, `KV-145`, `KV-146`, `KV-147`, `KV-148`, `KV-162` | 41 SP | `KV-142` (`postman/KrishiVaani AI.postman_collection.json` already updated) |
| **Week 8** | `KV-169`, `KV-170`, `KV-171`, `KV-172`, `KV-173`, `KV-174`, `KV-175`, `KV-176`, `KV-178` | 31 SP | `docs/architecture/krishivaani-architecture.svg`, `README` templates |

---

## WEEK 4 (21 SP)

### KV-078 — Implement `chat_history` Persistence (Save/Load) · 3 SP
**What is missing:** Currently `ChatController` stores rows in `questions` (`Question`), with no per-user `chat_history` table/session scoping or frontend load-on-startup.
**Files:**
- Create `backend/src/main/java/com/example/krishivaanibackend/entity/ChatHistory.java`
- Create `backend/src/main/java/com/example/krishivaanibackend/repository/ChatHistoryRepository.java`
- Create `backend/src/main/java/com/example/krishivaanibackend/service/ChatHistoryService.java`
- Update `ChatController.java` & `frontend/src/components/Chat.jsx`

```java
// backend/src/main/java/com/example/krishivaanibackend/entity/ChatHistory.java
package com.example.krishivaanibackend.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "chat_history", indexes = {
        @Index(name = "idx_ch_user_email", columnList = "user_email"),
        @Index(name = "idx_ch_session_id", columnList = "session_id")
})
public class ChatHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_email", length = 150)
    private String userEmail;

    @Column(name = "session_id", nullable = false, length = 64)
    private String sessionId;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String query;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String answer;

    @Column(length = 10)
    private String language = "en";

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }

    public ChatHistory() {}

    public ChatHistory(String userEmail, String sessionId, String query, String answer, String language) {
        this.userEmail = userEmail;
        this.sessionId = sessionId;
        this.query = query;
        this.answer = answer;
        this.language = language;
    }

    public Long getId() { return id; }
    public String getUserEmail() { return userEmail; }
    public String getSessionId() { return sessionId; }
    public String getQuery() { return query; }
    public String getAnswer() { return answer; }
    public String getLanguage() { return language; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
```

```java
// backend/src/main/java/com/example/krishivaanibackend/repository/ChatHistoryRepository.java
package com.example.krishivaanibackend.repository;

import com.example.krishivaanibackend.entity.ChatHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ChatHistoryRepository extends JpaRepository<ChatHistory, Long> {
    List<ChatHistory> findByUserEmailOrderByCreatedAtAsc(String userEmail);
    List<ChatHistory> findBySessionIdOrderByCreatedAtAsc(String sessionId);
}
```

```java
// backend/src/main/java/com/example/krishivaanibackend/service/ChatHistoryService.java
package com.example.krishivaanibackend.service;

import com.example.krishivaanibackend.entity.ChatHistory;
import com.example.krishivaanibackend.repository.ChatHistoryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
@Transactional
public class ChatHistoryService {

    private final ChatHistoryRepository repository;

    public ChatHistoryService(ChatHistoryRepository repository) {
        this.repository = repository;
    }

    public ChatHistory saveEntry(String userEmail, String sessionId, String query, String answer, String language) {
        String resolvedSession = (sessionId != null && !sessionId.isBlank()) ? sessionId : "default";
        return repository.save(new ChatHistory(userEmail, resolvedSession, query, answer, language));
    }

    @Transactional(readOnly = true)
    public List<ChatHistory> loadForUser(String userEmail) {
        return repository.findByUserEmailOrderByCreatedAtAsc(userEmail);
    }

    @Transactional(readOnly = true)
    public List<ChatHistory> loadForSession(String sessionId) {
        return repository.findBySessionIdOrderByCreatedAtAsc(sessionId);
    }
}
```

In `ChatController.java`, inject `ChatHistoryService` and `Authentication` (nullable when unauthenticated), save into `chatHistoryService.saveEntry(...)` in `sendMessage`, and load via `GET /api/v1/chat/history` (using `userEmail` or `sessionId`).  
**Verify:** `POST /api/v1/chat/message` followed by `GET /api/v1/chat/history` returns the saved entry across app restarts.

---

### KV-079 — Configure Docker Compose for Backend, Frontend and PostgreSQL · 5 SP
**Files:** Create `docker-compose.yml` at project root and `.env.docker.example`.

```yaml
# docker-compose.yml
services:
  postgres:
    image: pgvector/pgvector:pg16
    container_name: krishivaani-postgres
    environment:
      POSTGRES_DB: ${POSTGRES_DB:-krishivaani}
      POSTGRES_USER: ${DB_USERNAME:-postgres}
      POSTGRES_PASSWORD: ${DB_PASSWORD:-postgres}
    ports:
      - "5432:5432"
    volumes:
      - pgvector_data:/var/lib/postgresql/data
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U ${DB_USERNAME:-postgres} -d ${POSTGRES_DB:-krishivaani}"]
      interval: 10s
      timeout: 5s
      retries: 5

  backend:
    build:
      context: ./backend
      dockerfile: Dockerfile
    container_name: krishivaani-backend
    depends_on:
      postgres:
        condition: service_healthy
    environment:
      DB_URL: jdbc:postgresql://postgres:5432/${POSTGRES_DB:-krishivaani}
      DB_USERNAME: ${DB_USERNAME:-postgres}
      DB_PASSWORD: ${DB_PASSWORD:-postgres}
      JWT_SECRET: ${JWT_SECRET}
      GROQ_API_KEY: ${GROQ_API_KEY}
      GEMINI_API_KEY: ${GEMINI_API_KEY}
    ports:
      - "8080:8080"

  frontend:
    build:
      context: ./frontend
      dockerfile: Dockerfile
    container_name: krishivaani-frontend
    depends_on:
      - backend
    ports:
      - "5173:80"

volumes:
  pgvector_data:
```

**Verify:** `docker compose up --build -d` then `curl http://localhost:8080/api/v1/health` and open `http://localhost:5173`.

---

### KV-080 — Write Spring Boot Integration Tests for RAG Pipeline · 5 SP
**Files:** Create `backend/src/test/java/com/example/krishivaanibackend/integration/RagPipelineIntegrationTest.java`.

```java
package com.example.krishivaanibackend.integration;

import com.example.krishivaanibackend.dto.ChatRequestDTO;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(locations = "classpath:application-test.properties")
class RagPipelineIntegrationTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean private VectorStore vectorStore;
    @MockitoBean private ChatClient chatClient;

    @Test
    void endToEndChatMessage_persistsToH2AndReturnsSources() throws Exception {
        Document retrieved = Document.builder()
                .id("chunk-1")
                .text("Wheat rust is treated with Propiconazole 25 EC at 1 ml/litre.")
                .metadata(Map.of("title", "Wheat Rust Control", "source", "ICAR", "chunkId", "1-chunk-0"))
                .score(0.91)
                .build();

        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(retrieved));

        ChatClient.ChatClientRequestSpec reqSpec = mock(ChatClient.ChatClientRequestSpec.class);
        ChatClient.CallResponseSpec callSpec = mock(ChatClient.CallResponseSpec.class);
        when(chatClient.prompt()).thenReturn(reqSpec);
        when(reqSpec.user(anyString())).thenReturn(reqSpec);
        when(reqSpec.call()).thenReturn(callSpec);
        when(callSpec.content()).thenReturn("* Spray Propiconazole 25 EC at 1 ml/litre.");

        mockMvc.perform(post("/api/v1/chat/message")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChatRequestDTO("How to treat wheat rust?", "en"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.answer").value("* Spray Propiconazole 25 EC at 1 ml/litre."))
                .andExpect(jsonPath("$.data.sources[0].title").value("Wheat Rust Control"));

        mockMvc.perform(get("/api/v1/chat/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].content").value("How to treat wheat rust?"));
    }
}
```

**Verify:** `.\mvnw.cmd test -Dtest=RagPipelineIntegrationTest`.

---

### KV-081 — Write JUnit Controller Tests for `ChatController` · 3 SP
**Already mostly done:** `ChatControllerTest.java` already exists with 8 passing tests!
**What to add:** Add a test verifying non-empty `sources` citations in `POST /api/v1/chat/message` and invalid path variable `GET /api/v1/chat/history/abc` returning `400`.

```java
// Add inside backend/src/test/java/com/example/krishivaanibackend/Controller/ChatControllerTest.java
    @Test
    @DisplayName("POST /api/v1/chat/message - Returns RAG source citations")
    void testSendMessage_IncludesSources() throws Exception {
        SourceCitationDTO citation = new SourceCitationDTO();
        citation.setTitle("Wheat Rust Control");
        citation.setSource("ICAR");
        citation.setChunkId("1-chunk-0");

        when(questionService.submitQuestion(anyString(), anyString())).thenReturn(sampleQuestion);
        when(ragService.answerWithCitations(anyString(), anyString()))
                .thenReturn(new RagService.RagAnswerResult("Spray Propiconazole.", List.of(citation)));
        when(questionService.updateAnswer(any(), anyString())).thenReturn(sampleQuestion);

        mockMvc.perform(post("/api/v1/chat/message")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChatRequestDTO("Wheat rust treatment?", "en"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.sources[0].title").value("Wheat Rust Control"))
                .andExpect(jsonPath("$.data.sources[0].chunkId").value("1-chunk-0"));
    }

    @Test
    @DisplayName("GET /api/v1/chat/history/abc - Non-numeric ID returns 400")
    void testGetMessageById_InvalidIdType_Returns400() throws Exception {
        mockMvc.perform(get("/api/v1/chat/history/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }
```

---

### KV-083 — Connect React Chat to RAG API · 5 SP
**Already mostly done:** `Chat.jsx` calls `sendChatMessage` (`POST /api/v1/chat/message`), displays `answer`, renders `SourceList` citations, and handles retries.
**What is left:** Load history on mount (`getChatHistory()` from `chatService.js`) and wire the **+ New conversation** button cleanly.

```jsx
// Add inside frontend/src/components/Chat.jsx
  useEffect(() => {
    let active = true;
    async function loadHistory() {
      try {
        const items = await getChatHistory();
        if (!active || items.length === 0) return;
        const hydrated = items.flatMap((q) => {
          const rows = [{ id: `q-${q.id}`, role: 'user', content: q.content }];
          if (q.answer) {
            rows.push({
              id: `a-${q.id}`,
              role: 'assistant',
              content: q.answer,
              sources: Array.isArray(q.sources) ? q.sources : [],
            });
          }
          return rows;
        });
        setMessages([WELCOME_MESSAGE, ...hydrated]);
      } catch {
        // Keep welcome message silently if history fails
      }
    }
    loadHistory();
    return () => { active = false; };
  }, []);
```

---

## WEEK 5 — Multilingual System (19 SP)

### KV-091 — Add Language Parameter to Chat API · 3 SP
**Already partially done:** `ChatRequestDTO.language` defaults to `"en"`, and `RagService` reads it.
**What to tighten:** Validate `language` in `ChatRequestDTO.java` so unsupported codes fail fast with `400 Bad Request`.

```java
// backend/src/main/java/com/example/krishivaanibackend/dto/ChatRequestDTO.java
import jakarta.validation.constraints.Pattern;

    @Pattern(regexp = "^(en|hi|kn)$", message = "Language must be one of: en, hi, kn")
    private String language = "en";
```

---

### KV-093 — Add Language Detection Service (Spring Boot) · 3 SP
*(Implement before `KV-092` so `RagService` can inject it.)*  
**Files:** Create `backend/src/main/java/com/example/krishivaanibackend/service/LanguageDetectionService.java`.

```java
package com.example.krishivaanibackend.service;

import org.springframework.stereotype.Service;

@Service
public class LanguageDetectionService {

    public String detect(String text, String requestedLanguage) {
        if (text != null) {
            if (text.codePoints().anyMatch(cp -> Character.UnicodeBlock.of(cp) == Character.UnicodeBlock.DEVANAGARI)) {
                return "hi";
            }
            if (text.codePoints().anyMatch(cp -> Character.UnicodeBlock.of(cp) == Character.UnicodeBlock.KANNADA)) {
                return "kn";
            }
        }
        if (requestedLanguage != null && !requestedLanguage.isBlank()) {
            String normalized = requestedLanguage.trim().toLowerCase();
            if (normalized.equals("hi") || normalized.equals("kn") || normalized.equals("en")) {
                return normalized;
            }
        }
        return "en";
    }

    public String instructionFor(String languageCode) {
        return switch (languageCode) {
            case "hi" -> "कृपया अपना संपूर्ण उत्तर केवल और केवल सरल, स्पष्ट हिंदी (देवनागरी लिपि) में दें।";
            case "kn" -> "ದಯವಿಟ್ಟು ನಿಮ್ಮ ಸಂಪೂರ್ಣ ಉತ್ತರವನ್ನು ಸರಳ ಕನ್ನಡದಲ್ಲಿ ನೀಡಿ.";
            default -> "Please provide your complete answer in simple, clear English.";
        };
    }
}
```

---

### KV-092 — Implement Language-Aware Retrieval Routing in Backend · 5 SP
**What to do:** Tag ingested documents with `language` metadata (default `"en"`, or `"hi"`/`"kn"` when uploaded) and filter/prefer documents matching the resolved language in `RagService` (falling back to unfiltered search when no language-specific chunks match).

```java
// Update RagService.java retrieveSimilarDocuments(String query, String resolvedLang):
    private List<Document> retrieveSimilarDocuments(String query, String resolvedLang) {
        SearchRequest filtered = SearchRequest.builder()
                .query(query)
                .topK(TOP_K)
                .similarityThreshold(SIMILARITY_THRESHOLD)
                .filterExpression("language == '" + resolvedLang + "'")
                .build();

        List<Document> docs = vectorStore.similaritySearch(filtered);
        if (docs == null || docs.isEmpty()) {
            // Cross-lingual fallback using multilingual Gemini embeddings
            docs = vectorStore.similaritySearch(
                    SearchRequest.builder()
                            .query(query)
                            .topK(TOP_K)
                            .similarityThreshold(SIMILARITY_THRESHOLD)
                            .build()
            );
        }
        return docs != null ? docs : List.of();
    }
```

---

### KV-109 — Implement Language Selector Dropdown (`EN/HI/KN`) · 3 SP
**Files:** Update `frontend/src/services/chatService.js` and `frontend/src/components/Chat.jsx`.

```jsx
// In Chat.jsx state:
const [language, setLanguage] = useState('auto'); // 'auto' | 'en' | 'hi' | 'kn'

// In Chat.jsx header:
<select
  className="form-select form-select-sm"
  style={{ width: 'auto' }}
  aria-label="Response language"
  value={language}
  onChange={(e) => setLanguage(e.target.value)}
>
  <option value="auto">Auto Detect</option>
  <option value="en">English (EN)</option>
  <option value="hi">हिन्दी (HI)</option>
  <option value="kn">ಕನ್ನಡ (KN)</option>
</select>

// When calling sendChatMessage:
const resolvedLang = language === 'auto' ? detectLanguage(text) : language;
const { id, answer, sources } = await sendChatMessage(text, resolvedLang);
```

---

### KV-112 — Add Multilingual Source Display and Responsive Testing · 3 SP
**What to do:**
1. Add `language` badge to `SourceCitationDTO.java` and `SourceCard.jsx` (`EN`, `HI`, `KN` pill + localized `"Sources"` / `"Page"` labels based on `message.language`).
2. Test `Chat.jsx` + `SourceCard.jsx` in Chrome DevTools at `375px` (mobile), `768px` (tablet), and `1280px` (desktop) for Hindi/Kannada wrapping (`overflow-wrap: anywhere` is already on `.kv-source-title` and `.message-bubble`).

```jsx
// In SourceCard.jsx inside .kv-source-meta:
{item.language && (
  <span className="kv-source-badge">{item.language.toUpperCase()}</span>
)}
```

---

## WEEK 6 — Security, Voice, Docker & MVP Integration (36 SP)

### KV-122 — Complete Spring Security JWT Filter Chain · 5 SP
**Already mostly done:** `JwtAuthenicationFilter.java` and `SecurityConfig.java` are wired.
**What is missing:** Add a clean JSON `401 Unauthorized` `AuthenticationEntryPoint` in `SecurityConfig.java` so unauthenticated calls return `ErrorResponseDTO` JSON instead of an empty 403 body.

```java
// Add inside SecurityConfig.filterChain(HttpSecurity http):
        .exceptionHandling(ex -> ex
                .authenticationEntryPoint((request, response, authException) -> {
                    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                    response.setContentType("application/json");
                    response.getWriter().write(
                            "{\"status\":401,\"error\":\"Unauthorized\",\"message\":\"Authentication token is missing or invalid.\"}"
                    );
                })
        )
```

---

### KV-123 — Secure All REST Endpoints with Role-Based Access · 5 SP
**Files:** `AppConfig.java`, `SecurityConfig.java`, `JwtService.java`.
1. Ensure `AppConfig`'s `UserDetailsService` maps `User.getRole()` to `SimpleGrantedAuthority("ROLE_" + user.getRole())` (note `User.java` already has `role = "USER"`).
2. Enable `@EnableMethodSecurity` on `SecurityConfig.java` and lock admin-only ingestion routes:

```java
// In SecurityConfig.java authorizeHttpRequests:
        .requestMatchers("/api/auth/**", "/api/v1/health/**").permitAll()
        .requestMatchers("/api/v1/ai/ingest", "/api/v1/documents/**", "/api/v1/knowledge/upload").hasRole("ADMIN")
        .requestMatchers("/api/v1/chat/**", "/api/v1/ai/ask", "/api/v1/knowledge/search", "/api/v1/voice/**").permitAll() // or .authenticated()
        .anyRequest().authenticated()
```

*(Update `DocumentControllerTest` / `KnowledgeController` tests with `@WithMockUser(roles = "ADMIN")` if filters are enabled.)*

---

### KV-124 — Integrate Voice Endpoints into Backend API · 3 SP
**What is missing:** `VoiceController` exists (`POST /api/v1/voice/transcribe`), but `SpeechService.java` is a stub returning `"[ASR not integrated yet]"`. Wire it to Groq's OpenAI-compatible Whisper endpoint (`whisper-large-v3-turbo`).

```java
// backend/src/main/java/com/example/krishivaanibackend/service/SpeechService.java
package com.example.krishivaanibackend.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;

@Service
public class SpeechService {

    private final RestClient restClient;
    private final String groqApiKey;

    public SpeechService(@Value("${spring.ai.openai.api-key}") String groqApiKey) {
        this.groqApiKey = groqApiKey;
        this.restClient = RestClient.builder()
                .baseUrl("https://api.groq.com/openai/v1")
                .build();
    }

    public String transcribe(MultipartFile audioFile, String language) {
        try {
            ByteArrayResource fileResource = new ByteArrayResource(audioFile.getBytes()) {
                @Override
                public String getFilename() {
                    return audioFile.getOriginalFilename() != null ? audioFile.getOriginalFilename() : "audio.webm";
                }
            };

            MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
            body.add("file", fileResource);
            body.add("model", "whisper-large-v3-turbo");
            if (language != null && !language.isBlank()) {
                body.add("language", language);
            }

            Map<?, ?> response = restClient.post()
                    .uri("/audio/transcriptions")
                    .header("Authorization", "Bearer " + groqApiKey)
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(body)
                    .retrieve()
                    .body(Map.class);

            return response != null && response.get("text") != null
                    ? String.valueOf(response.get("text")).trim()
                    : "";
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read uploaded audio file", e);
        }
    }
}
```

**Verify:** `curl -X POST http://localhost:8080/api/v1/voice/transcribe -H "Authorization: Bearer <TOKEN>" -F "audio=@sample.wav" -F "language=hi"`.

---

### KV-125 & KV-126 — Auth + JWT & E2E Auth + Chat + Voice Integration Tests · 8 SP
**Files:** Create `AuthJwtIntegrationTest.java` and `EndToEndFlowIntegrationTest.java` under `backend/src/test/java/com/example/krishivaanibackend/integration/`.

```java
// AuthJwtIntegrationTest.java (KV-126)
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(locations = "classpath:application-test.properties")
class AuthJwtIntegrationTest {
    @Autowired private MockMvc mockMvc;
    private final ObjectMapper mapper = new ObjectMapper();
    @MockitoBean private VectorStore vectorStore;

    @Test
    void registerLoginAndAccessProtectedEndpoint() throws Exception {
        String email = "jwt-" + System.currentTimeMillis() + "@test.com";
        RegisterRequestDTO reg = new RegisterRequestDTO();
        reg.setName("Farmer Test");
        reg.setEmail(email);
        reg.setPassword("Password123");

        String resJson = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(reg)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        String token = mapper.readTree(resJson).get("token").asText();

        mockMvc.perform(get("/api/v1/questions"))
                .andExpect(status().is4xxClientError()); // No token

        mockMvc.perform(get("/api/v1/questions")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }
}
```

For **KV-125**, extend that flow in `EndToEndFlowIntegrationTest` by mocking `SpeechService` and `ChatClient`, calling `/api/auth/login` -> `/api/v1/voice/transcribe` -> `/api/v1/chat/message` -> `/api/v1/chat/history`.

---

### KV-127 — Secure `.env` & Environment Variables for Docker · 2 SP
**What to do:**
1. Create `.env.example` at repo root listing `POSTGRES_DB`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, `GROQ_API_KEY`, `GEMINI_API_KEY` (empty placeholders only).
2. Add `.env` and `.env.*` (with `!.env.example`) to `frontend/.dockerignore` and `backend/.dockerignore` so local secrets never enter Docker image layers.
3. Verify `git ls-files | findstr .env` shows only `.env.example` (never `.env` with real secrets).

---

### KV-131 — Polish Dashboard Layout and Complete Responsive Design · 3 SP
**What to do:** Add a mobile sidebar drawer toggle (`<button className="mobile-menu-btn">`) in `Chat.jsx` / `Chat.css` (currently `@media (max-width: 700px)` hides `.chat-sidebar` completely), add a clear active language indicator, and verify Login/Register/Chat overflow on `375px` width.

---

### KV-132 — Complete MVP Integration and Smoke Test · 8 SP
**What to do:** Run the full stack (`docker compose up --build`), execute the smoke sequence (Health -> Register/Login -> Seed Ingest -> Knowledge Upload -> Search -> Chat in EN/HI/KN -> Citations visible in UI -> Voice Transcribe), and fix any startup or CORS/network issues.

---

## WEEK 7 — Testing, Postman & Research Experiments (41 SP)

### KV-139 — Configure JUnit 5 and Write Controller Unit Tests · 3 SP
**What is left:** You already have `ChatControllerTest` and `DocumentControllerTest`. Add `@WebMvcTest` unit tests for `KnowledgeControllerTest`, `AuthControllerTest`, `QuestionControllerTest`, `HealthControllerTest`, and `VoiceControllerTest`.

```java
// backend/src/test/java/com/example/krishivaanibackend/Controller/KnowledgeControllerTest.java
@WebMvcTest(KnowledgeController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class KnowledgeControllerTest {
    @Autowired private MockMvc mockMvc;
    @MockitoBean private KnowledgeService knowledgeService;
    @MockitoBean private JwtService jwtService;
    @MockitoBean private JwtAuthenicationFilter jwtAuthenicationFilter;

    @Test
    void uploadKnowledgeFile_returns201() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "guide.txt", "text/plain", "Wheat guide".getBytes());
        AgriculturalDocument doc = new AgriculturalDocument("Wheat", "Wheat guide", "crop", "ICAR");
        when(knowledgeService.ingestFile(any(), any(), any(), any(), any()))
                .thenReturn(new KnowledgeService.IngestResult(doc, 1));

        mockMvc.perform(multipart("/api/v1/knowledge/upload").file(file).param("title", "Wheat"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.chunksStored").value(1));
    }
}
```

*(Note: in `KnowledgeController.uploadKnowledgeFile`, `Map.of("documentId", result.document().getId(), ...)` throws `NullPointerException` if `getId()` is `null` in a mock—use `LinkedHashMap` or set an `id` in test fixtures!)*

---

### KV-140 — Configure Mockito and Write Service/Auth/JWT Tests · 5 SP
**Files:** Create `JwtServiceTest.java`, `AuthServiceTest.java`, and `EmbeddingServiceTest.java` under `backend/src/test/java/com/example/krishivaanibackend/service/`.
- `JwtServiceTest`: test `generateToken`, `extractEmail`, `isTokenValid` (valid, tampered, expired tokens using `ReflectionTestUtils.setField` with a Base64 256-bit test secret).
- `AuthServiceTest`: test `register` (new email vs duplicate email throwing `IllegalArgumentException`) and `login` (valid vs missing user).

---

### KV-141 — Write RAG Service and Retrieval Integration Tests · 5 SP
**What to do:** Expand `RagServiceTest.java` to cover `answerWithCitations(...)` (citations ordering, metadata mapping, empty retrieval fallback) and `LanguageDetectionServiceTest.java`.

---

### KV-142 — Create Postman API Collection and Document All Endpoints · 3 SP
**Already done in `postman/KrishiVaani AI.postman_collection.json`!**
**Remaining verification:** Import the collection into Postman (or run `newman run "postman/KrishiVaani AI.postman_collection.json"`) against the live server and add request/response examples for each folder.

---

### KV-144, KV-145, KV-146, KV-147 — Research Experiment Backends & Logging Service · 14 SP
Create an `experiment` package under `com.example.krishivaanibackend`:
- **Entity + Repo (`KV-147`):** `ExperimentLog` (`id`, `experimentType` [`A_LLM_ONLY`, `B_RAG`, `C_MULTILINGUAL_RAG`], `query`, `language`, `response`, `latencyMs`, `retrievedDocCount`, `createdAt`) + `ExperimentLogRepository`.
- **Service (`KV-147`):** `ExperimentLoggingService.measureAndLog(type, query, language, supplier)` using `System.nanoTime()` to compute `latencyMs`.
- **Controller (`KV-144`/`KV-145`/`KV-146`):** `ExperimentController` (`/api/v1/experiments`):
  - `POST /api/v1/experiments/llm-only` (**KV-144**): calls `chatClient` directly without `VectorStore` retrieval.
  - `POST /api/v1/experiments/rag` (**KV-145**): calls `ragService.answerWithCitations(query, "en")` and logs `retrievedDocCount`.
  - `POST /api/v1/experiments/multilingual-rag` (**KV-146**): detects language via `LanguageDetectionService` and calls `ragService.answerWithCitations(query, detectedLang)`.
  - `GET /api/v1/experiments/logs` (**KV-147**): exports recorded metrics for evaluation notebooks.

---

### KV-148 & KV-162 — Docker Full-Stack Testing & Frontend Page/Flow Testing · 10 SP
- **KV-148:** Run `docker compose up --build` and verify backend -> Postgres PgVector -> Nginx React frontend communication end-to-end.
- **KV-162:** Add Vitest + React Testing Library (`npm i -D vitest @testing-library/react @testing-library/jest-dom jsdom`) and write tests for `LoginPage`, `RegisterPage`, `ProtectedRoute`, `Chat` (mocking `chatService`), and `SourceCard`/`SourceList` (missing `page`/`sourceUrl`).

---

## WEEK 8 — Final Integration, Docs & Release Cleanup (31 SP)

- **KV-169 & KV-170 (Final System Integration Verification & Bug Fixes, 10 SP):** Run all JUnit/Integration tests, Vitest/ESLint/Vite build, and Docker Compose smoke test; fix remaining bugs (e.g., `KnowledgeController` `Map.of` null-id safety, `JwtAuthenicationFilter` class rename if desired).
- **KV-171 (`TECHNICAL_ARCHITECTURE.md`, 3 SP):** Document system architecture, Mermaid component diagram, PostgreSQL + PgVector schema, Spring AI Groq + Gemini setup, and React frontend structure.
- **KV-172 (`API_DOCUMENTATION.md`, 3 SP):** Document every endpoint from `postman/KrishiVaani AI.postman_collection.json` (method, path, auth requirement, request DTO, sample response, error codes `400`/`401`/`404`/`413`/`422`/`500`).
- **KV-173 (Local Docker Setup for Examiners, 2 SP):** Write step-by-step quickstart (`git clone`, copy `.env.example` -> `.env`, `docker compose up --build`, seed check, test credentials, demo queries).
- **KV-174 (Deployment-Ready Docker Containers, 3 SP):** Add non-root `USER` in `backend/Dockerfile`, Spring Boot Actuator `/actuator/health` or `/api/v1/health` `HEALTHCHECK`, and verify multi-stage image sizes.
- **KV-175 (GitHub Cleanup & `README.md`, 2 SP):** Merge/delete stale feature branches (`feature/Nithish`, `feature/vedh`, `feature/shantanu`, `feature/kv-016-spring-ai-research`), ensure `.env` is untracked, and update root `README.md`.
- **KV-176 (Final Code Review & Cleanup, 3 SP):** Remove dead code, unused imports, leftover debug logs, and verify consistent formatting.
- **KV-178 (Final JUnit / Postman Regression Pass, 5 SP):** Run `./mvnw test`, `npm run lint && npm run build`, and full Postman/Newman regression suite before final submission.
