# Dheeraj — Phase 0 evidence: tasks implemented in code

**Purpose.** The task report (13 Dec 2026) lists KV-047–053, KV-069, KV-070, KV-096 and KV-128 as
"implemented in code but not marked done". This file records, for each one, the code that
implements it, how it was checked, and what the check showed. Nothing here is estimated: every
number comes from a command run on 13 Dec 2026 against this repository.

## How the checks were run

| Check | Command / setup | Result |
|---|---|---|
| Backend unit + integration tests | `cd backend && sh mvnw test` (H2 test profile, mocked VectorStore/ChatClient) | Before Phase 0: 102 run, 0 failures, 0 errors. After adding the evidence test: 104 run, 0 failures, 0 errors, 2 skipped (the opt-in real-PDF check) |
| Real-PDF ingestion check (new) | `sh mvnw test -Dtest=DocumentIngestionPipelineRealPdfEvidenceTest -Dkv.evidence=true` — runs the real `DocumentIngestionPipeline` on both ICAR PDFs with production chunking values; VectorStore is mocked so no API key is needed | 2/2 pass; output below |
| Live backend against PostgreSQL 16 + pgvector 0.6.0 | Local Postgres in the cloud dev container (Docker daemon not available there), `java -jar target/KrishiVaani-backend-0.0.1-SNAPSHOT.jar` with `DB_URL=jdbc:postgresql://localhost:5432/krishivaani` and **placeholder** Groq/Gemini keys | App starts; schema + HNSW index created; embedding call rejected by Gemini with `400: Please pass a valid API key` |

**Not run live (blocked):** any real embedding, similarity search over real vectors, or chat answer.
No `GEMINI_API_KEY` / `GROQ_API_KEY` was available in the environment where these checks ran.
Those live checks are marked `BLOCKED: no API key` below and should be repeated once the keys
are configured.

### Real-PDF ingestion output (verbatim, `EVIDENCE|...` lines)

| PDF | rawDocs | extracted chars | chunks stored | chunks with `page` | with `language` | with `crop` | last chunk size (chars) | largest other chunk (chars) |
|---|---|---|---|---|---|---|---|---|
| `ICAR-En-Kharif-Agro-Advisories-for-Farmers-2025.pdf` | 1 | 1,636,833 | 501 | 0 | 0 | 0 | **761,731** | 2,315 |
| `ICAR-Kharif-Agro-Advisories-for-Farmers-2025__multi-language (1).pdf` | 1 | 1,557,415 | 501 | 0 | 0 | 0 | **1,367,554** | 2,358 |

Metadata keys on every chunk: `category, chunkId, chunkIndex, chunk_index, documentId,
parent_document_id, source, sourceUrl, title, total_chunks`.

### Live database state after starting the backend (local pgvector)

```
agricultural_vectors_index | CREATE INDEX agricultural_vectors_index ON public.agricultural_vectors
                             USING hnsw (embedding vector_cosine_ops)
reloptions on the index    | (none — pgvector defaults apply)
hnsw.ef_search             | 40
select count(*) from agricultural_vectors   -> 0   (embedding rejected: no valid key)
select count(*) from agricultural_documents -> 0   (embedAll() is @Transactional, so the seed rows rolled back with the failed embedding)
POST /api/v1/chat          -> HTTP 503 "AI service is currently unavailable. Please verify GROQ_API_KEY and GEMINI_API_KEY configuration."
GET  /api/v1/health        -> {"status":"UP"}
```

## Per-task evidence

Paths are relative to `backend/src/main/java/com/example/krishivaanibackend/` unless stated.

| Task | Implemented in (file : line → function) | How verified | Result | Verdict |
|---|---|---|---|---|
| **KV-047** PDF text extraction | `service/DocumentIngestionPipeline.java:47` `extractDocuments()` → `TikaDocumentReader` (`:68`); `.txt/.md` via `TextReader` | Real-PDF check on both ICAR PDFs | Extracts 1,636,833 chars (EN) and 1,557,415 chars (regional). Tika returns **one document per PDF with no page numbers**. Part of the regional PDF's Hindi uses a legacy (non-Unicode) font and comes out as Latin garbage, e.g. the last line extracts as `Hkou] ubZ fnYyh` | **Done – verified** (extraction works). Page loss and legacy-font Hindi are logged as limitations for KV-094 / KV-070. |
| **KV-048** Chunking with overlap | `service/DocumentIngestionPipeline.java:38` `TokenTextSplitter` (chunk 500 tokens, min 200 chars, max 500 chunks) | Real-PDF check + Spring AI 2.0.1 source (`TokenTextSplitter.doSplit`) | Chunking works, but (a) **there is no overlap** — Spring AI's `TokenTextSplitter` has no overlap option; (b) **after 500 chunks the splitter appends all remaining text as one extra chunk**: 761,731 chars (47% of EN text) and 1,367,554 chars (88% of the regional text, including all Hindi/Kannada pages) end up in a single chunk | **Partial — keep IN PROGRESS.** Fix planned in Phase 1 (raise/remove cap, add overlap, per-page splitting). |
| **KV-049** Chunk metadata (crop, category, language, source) | `service/DocumentIngestionPipeline.java:104-116` `chunkAndStore()`; `service/EmbeddingService.java:49` `toVectorDocument()` | Real-PDF check (metadata keys on captured chunks) | `category`, `source`, `title`, `chunkId`, `sourceUrl` present. **`language` and `crop` are never written**, and `page` is absent for PDFs | **Partial — keep IN PROGRESS.** Fixed under KV-072 in Phase 1. |
| **KV-050** Multilingual embedding model | `resources/application.properties:27-30` (Gemini `gemini-embedding-2-preview`, 1536 dims, OpenAI-compatible endpoint); `config/SpringAIConfig.java:28` response fixer | Live startup | Embedding request is built and sent to `generativelanguage.googleapis.com`, which answers `400: Please pass a valid API key` → wiring is correct; no vector produced | **Done in code – needs live check** (BLOCKED: no API key) |
| **KV-051** Persist embeddings in PGVector | `service/EmbeddingService.java:39` `embedAndStore()`, `:70` `embedAll()`; `service/DocumentIngestionPipeline.java:122` `vectorStore.add()` | `EmbeddingServiceTest`, `KnowledgeServiceTest` (mocked store); live DB | Unit tests pass. Live: table `agricultural_vectors` (vector(1536)) created; **0 rows** because embedding was rejected | **Done in code – needs live check** (BLOCKED: no API key) |
| **KV-052** Cosine similarity search | `application.properties:35` `distance-type=cosine_distance`; `service/RagService.java:76-90` and `service/KnowledgeServiceImpl.java:80` `similaritySearch()` | Live DB index definition | Index is `USING hnsw (embedding vector_cosine_ops)` — cosine confirmed at DB level | **Done – verified (index level)**; live search BLOCKED: no API key |
| **KV-053** Top-K + metadata filtering | `service/RagService.java:23-25` (TOP_K=4, over-fetch ×3, threshold 0.3), `:76` `filterExpression("language == '…'")`, `:81` unfiltered fallback, `:108` de-duplication | `RagServiceTest` (8 tests incl. fallback and de-dup) | Top-K, threshold, over-fetch and de-dup behave as tested. **The language filter can never match** real ingested chunks (no chunk has `language`, see KV-049), so every query silently takes the unfiltered fallback. Tests did not catch this because they mock the store with documents that already carry `language` | **Partial — keep IN PROGRESS** until KV-072 lands. |
| **KV-069** Context construction | `service/RagService.java:127` `generateAnswerFromDocs()` — joins retrieved chunks into the `Retrieved Agricultural Context` block (`:153`) with language instruction | `RagServiceTest.answerWithRag_whenDocumentsFound_augmentsPromptWithContext`, `…_whenNoDocumentsFound_usesFallbackContext` | Pass | **Done – verified (unit tests)** |
| **KV-070** Source-grounded answer + citations | `dto/SourceCitationDTO.java:21` `from()` (title, source, category, language, page, chunkId, sourceUrl, excerpt, score); `service/RagService.java:60`; `Controller/ChatController.java:66,97` | `RagPipelineIntegrationTest.endToEndChatMessage_persistsHistoryAndReturnsCitations`, `KnowledgeServiceTest.retrieveCitations_happyPath_mapsMetadataAndScore` | Pass. Caveat: for real PDF chunks `page` and `language` will be `null` in citations (not written at ingestion) | **Done – verified (tests)**, page/language gap tracked under KV-072 |
| **KV-096** Multilingual embedding in Spring AI | Same wiring as KV-050; one embedding space for EN/HI/KN; cross-lingual fallback `service/RagService.java:81` | Live startup (request reaches Gemini) | Integrated; multilingual retrieval quality not measurable without a key | **Done in code – needs live check** (BLOCKED: no API key) |
| **KV-128** PostgreSQL + PGVector in Docker Compose | `docker-compose.yml` (`pgvector/pgvector:pg16`, healthcheck, backend `depends_on: service_healthy`) | Static review; Docker daemon not available in the check environment, so the same stack (PostgreSQL 16 + pgvector 0.6.0) was run natively | Backend starts against PG16+pgvector and creates its schema and HNSW index | **Done – needs my review**: run `docker compose up -d postgres` once on your machine to tick it |

## Findings to act on (carried into Phase 1)

1. **Chunk-cap overflow (KV-048).** `krishivaani.ingestion.max-num-chunks=500` plus Spring AI's
   "append the remainder" behaviour puts 47–88% of each ICAR PDF into one giant chunk. Most of
   the knowledge base (and all Hindi/Kannada content) is effectively unretrievable as configured.
2. **No `language` / `crop` / `page` on chunks (KV-049, KV-053, KV-070, KV-072).** The language
   filter in `RagService` is a no-op against real data, so Experiment B ("English RAG") currently
   retrieves from all languages.
3. **Legacy-font Hindi (KV-094).** Some Hindi pages of the regional PDF are in a non-Unicode font
   and extract as Latin characters; those pages need OCR or a Unicode source before ingestion.
4. **Seed rollback.** `EmbeddingService.embedAll()` is `@Transactional`, so when embedding fails
   the four seed documents are not saved either (observed: 0 rows). Harmless, but worth knowing
   when reading row counts.
