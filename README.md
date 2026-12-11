# KrishiVaani AI

**Multilingual RAG-Based Agricultural Information Assistant for Indian Farmers**

KrishiVaani AI helps farmers ask agricultural questions (crops, pest management, soil health, irrigation) in **English (`en`)**, **Hindi (`hi`)**, and **Kannada (`kn`)** via text or voice (Whisper ASR) and receive grounded, citation-backed answers powered by **Spring Boot**, **Spring AI**, **PostgreSQL + PGVector**, and **React**.

---

## Key Features

- **Grounded Multilingual RAG (`en`, `hi`, `kn`):** Automatic script/language detection (`LanguageDetectionService`), language-aware PGVector retrieval with cross-lingual fallback (`RagService`), and structured source citations (`SourceCitationDTO`).
- **Document & Knowledge Ingestion:** JSON upload (`/api/v1/documents/upload`) and multipart file upload (`.pdf`, `.docx`, `.txt`, `.md`, `.html` via Apache Tika & `TokenTextSplitter` at `/api/v1/knowledge/upload`), plus semantic search (`/api/v1/knowledge/search`).
- **JWT Authentication & Role-Based Access Control:** Stateless Spring Security JWT filter chain (`/api/auth/register`, `/api/auth/login`), `USER` and `ADMIN` roles, and structured JSON error handling (`GlobalExceptionHandler`).
- **Voice Transcription:** Audio upload transcription via Groq Whisper (`whisper-large-v3-turbo`) at `/api/v1/voice/transcribe`.
- **Chat Persistence:** Saves both Q&As (`questions`) and user/session-scoped `chat_history` entries.
- **Research Experiment Endpoints:** Built-in evaluation endpoints (`/api/v1/experiments/llm-only`, `/rag`, `/multilingual-rag`, `/logs`) logging response text, latency (`ms`), and retrieved document counts.
- **Responsive React + Bootstrap 5 UI:** Protected routes, login/register validation, language selector (`auto/en/hi/kn`), source citation cards, loading spinner, and error retry state.

---

## Tech Stack

| Layer | Technology |
| :--- | :--- |
| **Backend** | Java 21, Spring Boot 4.1.1, Spring AI 2.0.1, Spring Security (JWT), Spring Data JPA |
| **Database & Vector Store** | PostgreSQL 16 + PGVector (1536-dim HNSW cosine index) |
| **AI & Speech** | Groq OpenAI-compatible Chat (`openai/gpt-oss-120b`) & Whisper (`whisper-large-v3-turbo`), Gemini Embeddings (`gemini-embedding-2-preview`) |
| **Frontend** | React 19, Vite 8, Bootstrap 5, Axios, React Router v7 |
| **Testing** | JUnit 5, Mockito, MockMvc, H2, Vitest, React Testing Library, Postman |
| **Deployment** | Docker & Docker Compose (PGVector + Spring Boot + Nginx) |

---

## Quick Start (Docker Compose)

1. **Configure environment variables:**
   ```bash
   cp .env.example .env
   # Set POSTGRES_DB, DB_USERNAME, DB_PASSWORD, JWT_SECRET, GROQ_API_KEY, GEMINI_API_KEY
   ```
   Generate a Base64 256-bit `JWT_SECRET`:
   ```bash
   openssl rand -base64 32
   ```

2. **Build & launch all containers:**
   ```bash
   docker compose up --build -d
   ```

3. **Verify services:**
   - Health API: `curl http://localhost:8080/api/v1/health`
   - Frontend UI: `http://localhost:5173`

See [docs/DOCKER_SETUP.md](docs/DOCKER_SETUP.md) for full examiner/deployment instructions.

---

## Local Development & Testing

### Backend (Spring Boot + JUnit 5)
```bash
cd backend
./mvnw test
```

### Frontend (React + ESLint + Vitest + Vite)
```bash
cd frontend
npm ci
npm run lint
npm test
npm run build
```

---

## Documentation & API Collection

- [Technical Architecture](docs/TECHNICAL_ARCHITECTURE.md)
- [REST API Documentation](docs/API_DOCUMENTATION.md)
- [Local Docker Setup Guide](docs/DOCKER_SETUP.md)
- [Postman Collection](postman/KrishiVaani%20AI.postman_collection.json)
