# KrishiVaani AI — Technical Architecture

## 1. System Overview
KrishiVaani AI is a multilingual, voice-enabled agricultural advisory platform powered by **Retrieval-Augmented Generation (RAG)** across **English (`en`)**, **Hindi (`hi`)**, and **Kannada (`kn`)**.

```mermaid
flowchart TB
    subgraph Client ["React 19 + Vite 8 Frontend"]
        UI[Login / Register / Chat / SourceCard UI]
        AX[apiClient.js & chatService.js - Axios + JWT]
        UI --> AX
    end

    subgraph Backend ["Spring Boot 4.1.1 (Java 21)"]
        SEC[SecurityConfig + JwtAuthenicationFilter]
        CTRL[REST Controllers: Auth, Chat, Document, Knowledge, Voice, AI, Experiments, Health]
        SVC[Services: RagService, KnowledgeService, LanguageDetectionService, ChatHistoryService, SpeechService, ExperimentLoggingService]
        PIPE[DocumentIngestionPipeline - Tika + TextReader + TokenTextSplitter]
        SEC --> CTRL --> SVC --> PIPE
    end

    subgraph Data ["Data & Vector Persistence"]
        PG[(PostgreSQL 16 - users, questions, chat_history, agricultural_documents, experiment_logs)]
        PGV[(PgVector - public.agricultural_vectors, 1536-d HNSW cosine)]
    end

    subgraph AI ["External AI Providers"]
        GROQ[Groq OpenAI-Compatible API - openai/gpt-oss-120b & whisper-large-v3-turbo]
        GEM[Google Gemini OpenAI-Compatible API - gemini-embedding-2-preview]
    end

    AX -->|HTTPS / REST + JWT| SEC
    SVC -->|JPA / Hibernate| PG
    PIPE -->|VectorStore.add| PGV
    SVC -->|similaritySearch| PGV
    PIPE -->|Embeddings| GEM
    SVC -->|Chat / ASR| GROQ
```

---

## 2. Backend Layering (`com.example.krishivaanibackend`)
- **`config/`**: `SecurityConfig` (stateless JWT, JSON `401` entry point, role-based `ADMIN` ingestion rules, CORS for `localhost:5173`/`5174`), `AppConfig` (`UserDetailsService` mapping `ROLE_USER`/`ROLE_ADMIN`, `BCryptPasswordEncoder`), `SpringAIConfig` (`ChatClient` + `geminiEmbeddingIndexFixer` OkHttp interceptor), `DatabaseConfig` (auto-seed `CommandLineRunner`).
- **`Controller/`**: `AuthController`, `ChatController`, `QuestionController`, `DocumentController`, `KnowledgeController`, `AiController`, `VoiceController`, `ExperimentController`, `HealthController`.
- **`service/`**:
  - `DocumentIngestionPipeline`: Reads `.txt`/`.md` via `TextReader` and `.pdf`/`.docx`/`.html` via `TikaDocumentReader`, splits with `TokenTextSplitter.builder()`, attaches citation metadata (`documentId`, `title`, `source`, `category`, `page`, `chunkIndex`, `chunkId`, `sourceUrl`), and stores in `VectorStore`.
  - `KnowledgeServiceImpl`: Orchestrates file/text ingestion and semantic search returning `SourceCitationDTO` records.
  - `LanguageDetectionService`: Detects Devanagari (`hi`) and Kannada (`kn`) scripts or falls back to requested language / `en`.
  - `RagService`: Executes language-filtered PgVector search with cross-lingual fallback, builds grounded farmer prompts, calls Groq `ChatClient`, and returns `RagAnswerResult(answer, sources)`.
  - `ChatHistoryService`: Persists `chat_history` entries per `userEmail` and `sessionId`.
  - `SpeechService`: Calls Groq Whisper (`whisper-large-v3-turbo`) `/audio/transcriptions`.
  - `ExperimentLoggingService`: Measures latency (`ms`) and retrieved document counts across Experiment A (`A_LLM_ONLY`), B (`B_RAG`), and C (`C_MULTILINGUAL_RAG`).
- **`exception/`**: `GlobalExceptionHandler` returning structured `ErrorResponseDTO` (`400`, `401`, `404`, `413`, `422`, `500`).

---

## 3. Frontend Architecture (`frontend/src/`)
- **`App.jsx`**: React Router v7 with `ProtectedRoute` gating `/` on `kv_token`.
- **`services/`**: `apiClient.js` (Axios instance, `30s` timeout, JWT request interceptor, normalized error/401 response interceptor), `chatService.js` (`sendChatMessage`, `getChatHistory`, `deleteChatMessage`, `detectLanguage`), `authService.js`.
- **`components/`**: `Chat.jsx` (language selector `auto/en/hi/kn`, responsive mobile sidebar drawer, retry support), `Message.jsx`, `SourceList.jsx`, `SourceCard.jsx` (citation badges, page, similarity score, safe URL checks), `LoadingSpinner.jsx`, `ErrorState.jsx`, `AuthLayout.jsx`.
