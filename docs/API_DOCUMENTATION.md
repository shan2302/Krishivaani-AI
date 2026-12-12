# KrishiVaani AI — REST API Documentation

**Base URL:** `http://localhost:8080`  
**Standard Success Envelope (`ApiResponse<T>`):** `{ "success": true, "data": ..., "message": "..." }`  
**Standard Error Envelope (`ErrorResponseDTO`):** `{ "status": 400, "error": "...", "message": "...", "details": [...], "timestamp": "...", "path": "..." }`

---

## 1. Health
| Method | Endpoint | Auth | Description |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/health` | Public | Returns `{ status: "UP", message: "KrishiVaani AI backend is running" }` |

## 2. Authentication (`/api/auth`)
| Method | Endpoint | Auth | Body | Response |
| :--- | :--- | :--- | :--- | :--- |
| `POST` | `/api/auth/register` | Public | `{ "name", "email", "password" }` (min 8 chars) | `200 OK` `{ token, name, email, message }` (`400` on invalid/duplicate email) |
| `POST` | `/api/auth/login` | Public | `{ "email", "password" }` | `200 OK` `{ token, name, email, message }` (`400`/`401` on invalid credentials) |

## 3. Conversational RAG Chat (`/api/v1/chat`)
| Method | Endpoint | Auth | Description |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/chat` or `/api/v1/chat/message` | Public | Body: `{ "content": "...", "language": "en|hi|kn", "sessionId": "optional" }`. Returns `201 Created` with `ChatResponseDTO` including `answer` and `sources[]` (`SourceCitationDTO`). |
| `GET` | `/api/v1/chat/history` | Public | Lists saved Q&As (`200 OK`). |
| `GET` | `/api/v1/chat/history/{id}` | Public | Fetches single Q&A (`200 OK` or `404 Not Found`). |
| `GET` | `/api/v1/chat/history/sessions/{sessionId}` | Public | Fetches `chat_history` entries for a session (`200 OK`). |
| `DELETE` | `/api/v1/chat/history/{id}` | Public | Deletes entry (`204 No Content` or `404 Not Found`). |

## 4. Questions CRUD (`/api/v1/questions`) — Requires `Bearer <JWT>`
- `POST /api/v1/questions` — Create question (`201 Created`)
- `GET /api/v1/questions` — List all questions (`200 OK`)
- `GET /api/v1/questions/{id}` — Fetch by ID (`200 OK` / `404`)
- `PATCH /api/v1/questions/{id}/answer` — Update answer (`{ "answer": "..." }`, `200 OK`)
- `DELETE /api/v1/questions/{id}` — Delete (`204 No Content` / `404`)

## 5. Documents & Knowledge Base
| Method | Endpoint | Auth | Description |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/documents/upload` | `ROLE_ADMIN` | JSON `{ "title", "content", "category", "source" }` -> persists to PostgreSQL & embeds to PgVector (`201 Created`). |
| `POST` | `/api/v1/knowledge/upload` | `ROLE_ADMIN` | `multipart/form-data` (`file`, `title`, `category`, `source`, `sourceUrl`) -> Tika/Text chunking & PgVector upsert (`201 Created`, `422` on unreadable/empty file). |
| `GET` | `/api/v1/knowledge/search` | Public | Query params: `query`, `topK=4`, `threshold=0.3` -> returns `KnowledgeSearchResponseDTO` with `citations[]`. |

## 6. AI & Voice
- `POST /api/v1/ai/ingest` (`ROLE_ADMIN`) — Bulk-embeds DB documents (auto-seeding 4 ICAR/TNAU/GoI docs if empty).
- `POST /api/v1/ai/ask` (Public) — Direct RAG Q&A endpoint returning `QuestionResponseDTO`.
- `POST /api/v1/voice/transcribe` (Public) — `multipart/form-data` (`audio`, `language=auto|en|hi|kn`) -> transcribes audio via Groq Whisper (`whisper-large-v3-turbo`).
- `POST /api/v1/voice/tts` (Public) — Body: `{ "text": "...", "language": "en|hi|kn" }` -> synthesizes speech (`audio/wav`) via configured open-source TTS engine (`piper`, `espeak-ng`, OpenAI-compatible server, or Windows SAPI; returns `503` if no TTS binary is installed).
- `POST /api/v1/voice/query` (Public) — `multipart/form-data` (`audio`, `language=auto|en|hi|kn`, `sessionId`, `includeAudio=true`) -> executes full Whisper STT -> Language Detection -> RAG -> Persistence -> Optional TTS audio (`VoiceQueryResponseDTO`).

## 7. User Evaluation & Feedback (`/api/v1/feedback`) — Requires `Bearer <JWT>`
- `POST /api/v1/feedback` — Body: `{ "questionId", "query", "answer", "language", "experimentMode", "accuracyRating" (1-5), "relevanceRating" (1-5), "languageQualityRating" (1-5), "hallucinationObserved", "comments" }` -> records human evaluation (`201 Created`).
- `GET /api/v1/feedback?language=` — Lists recorded evaluations (`200 OK`).
- `GET /api/v1/feedback/summary` — Returns aggregate average ratings and hallucination rate percentage (`200 OK`).

## 8. Research Experiments (`/api/v1/experiments`) — Requires `Bearer <JWT>`
- `POST /api/v1/experiments/llm-only` — Experiment A baseline (no retrieval)
- `POST /api/v1/experiments/rag` — Experiment B (English RAG)
- `POST /api/v1/experiments/multilingual-rag` — Experiment C (auto-detected EN/HI/KN RAG)
- `GET /api/v1/experiments/logs?type=` — Export recorded query, response, latency (`latencyMs`), and `retrievedDocCount`.
