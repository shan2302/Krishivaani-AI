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

---

# Phase 1 — changes and evidence (2026-12-13)

Paths are relative to `backend/src/main/java/com/example/krishivaanibackend/` unless stated.
All counts come from `DocumentIngestionPipelineRealPdfEvidenceTest` (`sh mvnw test
-Dtest=DocumentIngestionPipelineRealPdfEvidenceTest -Dkv.evidence=true`), which runs the production
chunking settings on the real files with a mocked vector store.

## Ingestion fixes (KV-047, KV-048, KV-049)

| Finding (Phase 0) | Change | Evidence after the change |
|---|---|---|
| Tika returned one document per PDF with no page numbers | `service/DocumentIngestionPipeline.java:164` `extractPdfPages()` reads PDFs page by page with PDFBox; every page keeps `page` metadata | English PDF: 302 non-blank pages → 599 chunks, all carrying `page` |
| ICAR pages are two-page spreads whose text layer also holds the facing page, so plain extraction duplicates text | `:147` `VisibleAreaTextStripper` keeps only glyphs inside the page's crop box | Extracted English text fell from 1,636,833 to 817,362 chars; pages whose text equals the previous page: 1 (English), 0 (regional) |
| No overlap (Spring AI's `TokenTextSplitter` has none) | `:307` `withOverlap()` prepends up to `krishivaani.ingestion.chunk-overlap-chars=200` chars of the previous chunk of the same page, cut at whitespace | Unit test `DocumentIngestionPipelineChunkingTest` (overlap stays within a page) |
| After 500 chunks the splitter appended the rest as one giant chunk (47% / 88% of the text) | The splitter's per-input cap is applied per page; the per-upload limit `max-num-chunks=5000` throws (`:263`) instead of truncating | Largest chunk: 2,348 chars (English), 2,379 chars (regional) — no overflow chunk |
| No `language`, `crop`, `page` on chunks | `:248` `buildChunks()` writes `page`, `language` (explicit upload value, else detected from the chunk's script by `service/ChunkMetadataTagger.java:199`) and `crop` (`:234`, English/Hindi/Kannada vocabularies mapped to one English name) | English PDF: en = 599 chunks, 36 crops tagged. Hindi OCR text: hi = 653, 30 crops. Kannada OCR text: kn = 119 (+1 detected en; stored as kn because the uploader passes `language=kn`), 20 crops |

Regional PDF with the same pipeline (for reference, it is **not** ingested raw): 289 pages, 1,701 chunks,
languages bn=197, en=478, gu=89, hi=228, kn=128, ml=85, or=52, ta=57, te=272, und=115. Most "en"
chunks there are legacy-font Hindi that extracts as Latin text, which is why Hindi/Kannada are OCR'd.

## Metadata filtering (KV-053, KV-072)

- `service/MetadataFilter.java:51` `toExpression()` builds `language == … AND crop == … AND category == …`
  with Spring AI's `FilterExpressionBuilder` (values normalised: `Hindi` → `hi`, `paddy`/`धान`/`ಭತ್ತ` → `Rice`).
- `service/RagService.java:85` `retrieve()` searches with the filter; if nothing comes back it retries
  **without the language condition only** (`:94`), keeping crop and category.
- `service/KnowledgeServiceImpl.java:110` `retrieveCitations(…, MetadataFilter)` and
  `GET /api/v1/knowledge/search?language=&crop=&category=` expose the same filter; upload accepts
  `language` and `crop`.
- Verified against a real PostgreSQL 16 + pgvector 0.6.0 table by
  `integration/PgVectorMetadataFilterIntegrationTest` (6 tests, opt-in with `-Dkv.pgvector.url=…`):
  metadata stored as JSON, cosine ranking, language filter, crop filter (crop is a list; jsonpath `==`
  matches list members), crop AND category combined, and the language fallback keeping the crop condition. Unit tests: `RagServiceMetadataFilterTest` (4), `ChunkMetadataTaggerTest` (13),
  `DocumentIngestionPipelineChunkingTest` (6).

## Regional sources (KV-094, KV-095 preparation)

- `docs/agricultural_sources/metadata/regional_edition_page_map.csv`: state section → language, text encoding
  and the evidence for the language. In scope: 92 Hindi pages (11 states/UTs) and 14 Kannada pages (Karnataka).
- `research/scripts/prepare_regional_sources.py`: Tesseract OCR of those pages →
  `docs/agricultural_sources/processed/ICAR_KHARIF_2025_REGIONAL_{HI,KN}.txt` plus
  `ocr_quality_report.csv`. 5 section-boundary pages whose letters are mostly another script are left out
  (target-script share < 0.5). Kept: Hindi 89 pages, Kannada 12 pages; median page confidence 89.9 / 89.1.
  **The OCR text is unreviewed**: numbers and variety codes are sometimes misread.
- Live ingestion: **NOT COMPUTED** (no Gemini key). See `docs/task-evidence/ingestion_runs.md`.

## Source audit (KV-046, KV-133)

- `documents.json`: file paths corrected to the files on disk, SHA-256 and page counts added, OCR outputs
  listed as derived texts.
- `verification_log.csv`: 2 verified documents + 29 candidates from ICAR institutes, SAUs (UAS Bangalore,
  PAU), ICAR-CRIDA, IMD, ICRISAT and Vikaspedia, each with the URL found, status
  `pending_download_and_review`. Language split of the candidates: English 19, Hindi 4, Kannada 1,
  multilingual 1, to-verify 5. **Kannada sources are the gap**: only one Kannada candidate (IMD agromet
  bulletin) was found by search. None was downloaded: their hosts are not reachable from the build
  environment.

## Top-K sweep (KV-071)

- `research/scripts/topk_sweep.py`: K = 3, 5, 8, 10 over the answerable English questions; hit rate,
  precision@K, MRR; raw responses cached in `research/results/raw/topk_sweep.jsonl`. Scoring was checked
  against a mock backend with known answers.
- Result: **NOT COMPUTED** — the backend cannot embed queries without the Gemini key
  (`research/results/tables/kv071_topk_sweep.csv`, `research/results/kv071_topk_sweep_note.md`).

## Verdicts after Phase 1

| Task | Verdict |
|---|---|
| KV-047 | Done – verified (page-level PDF extraction) |
| KV-048 | Done – verified offline (overlap, no overflow chunk); live embedding still blocked |
| KV-049 | Done – verified offline (page, language, crop on every chunk) |
| KV-053 | Done – verified on real pgvector with a test embedding model; live Gemini search blocked |
| KV-072 | Done – verified on real pgvector; live search blocked |
| KV-046 / KV-133 | Audit done; candidates need manual download and review |
| KV-094 / KV-095 | Inputs and runner ready; live ingestion NOT COMPUTED (needs key) |
| KV-071 | Script ready and checked; numbers NOT COMPUTED (needs key) |

## Phase 2: evaluation datasets (KV-150, KV-151, KV-152, KV-099)

Location: `docs/research/datasets/` (the existing convention). Details: `docs/research/datasets/README.md`
sections 9 to 11.

- **KV-150 English, 50 -> 100.** The 48 original answerable rows were re-checked against the visible text
  of each cited page: 46 rows had at least one field that did not match the page (93 field changes, e.g. wrong
  page in the spread, wrong doses, wrong varieties, wrong state). Each change is logged in
  `english_corrections_log.csv`. Added ENQ051-ENQ098 (48 answerable, 16 more state sections) and
  ENQ099/ENQ100 (unanswerable controls: MSP and PMFBY do not occur in the document). IDs unchanged.
  The teammate's `validate_english_dataset.py` passes on the 100-row file.
- **KV-151 Hindi, 100.** 40 `native_source` questions written from the Hindi pages of the regional
  edition (9 states); 60 `machine_translated_needs_review` translations of English questions. The OCR
  misreads digits, so all numbers come from the page's own text layer (Kruti Dev or Unicode).
- **KV-152 / KV-099 Kannada, 100.** 41 `native_source` questions from the Karnataka pages 128-139
  (the only Kannada pages); 59 `machine_translated_needs_review` translations.
- **Shortfall (reported, not padded):** 100 per language is reached only with translations; 60 Hindi and
  59 Kannada rows still need review by a native speaker.
- **Validation** (`research/scripts/validate_datasets.py`, output in `validation_report.txt`): PASS.
  All numbers in the reference answer are on the cited page for 89/89 English, 91/91 Hindi and 94/94
  Kannada answerable rows that contain numbers. A negative run with 4 injected faults failed on all 4.

| Task | Verdict |
|---|---|
| KV-150 | Done – verified (100 rows, page-checked, validators pass) |
| KV-151 | Done – 100 rows; 60 translated rows need native-speaker review |
| KV-152 / KV-099 | Done – 100 rows; 59 translated rows need native-speaker review |

## Phase 3: experiments A/B/C (KV-153, KV-100, KV-129, KV-073, KV-097)

Design and status: `research/EXPERIMENTS.md`.

- **Finding that required a backend addition.** In `/api/v1/experiments/rag`, Experiment B asks for
  `"en"`, but `LanguageDetectionService.detect` decides from the question's script first. So for a
  Hindi or Kannada question, B used the same Hindi/Kannada filter and fallback as C. The experiment
  endpoints also return no citations, so precision/recall@K could not be measured. The teammate's
  endpoints are left untouched. Added, additively:
  - `RagService.retrieveOrThrow` and `RagService.answerFromDocuments`;
  - `ResearchEvaluationService`;
  - `POST /api/v1/research/evaluate` and `POST /api/v1/research/retrieve`.

  B now retrieves English chunks only, and every run returns its citations.
- **Tests.** 13 new tests: service 6, controller 4, RagService hooks 3. Full backend suite: 142 run,
  0 failures, 4 skipped (the 4 skipped were already there).
- **Harness.** `research/scripts/run_experiments.py` has five steps: answers, crosslang, judge,
  metrics, manual-sheet.
  - Raw calls are cached in `research/results/raw/*.jsonl` and resumed on re-run, with exponential
    backoff that honours `Retry-After`.
  - Judge prompts are saved in `research/prompts/`.
  - Statistics: Wilson and bootstrap CIs, paired sign-flip test, exact McNemar.
  - Checked end to end against a local mock server in a scratch copy of the repo: 108 answers, 340
    retrievals, 108 judgements, an injected 503 retried, cache resume. No mock output is committed.
- **KV-073.** `research/results/manual_eval_20.csv` has 20 questions (7 EN, 7 HI, 6 KN; seed 73;
  at least 2 native rows per regional language). Score columns are blank; the answer columns say
  NOT COMPUTED until the answers step has run.
- **Computed: offline lexical page-retrieval baseline** (`research/scripts/lexical_baseline.py`).
  This is not the KrishiVaani system.

  | direction | n | hit@4 | random hit@4 |
  |---|---|---|---|
  | en>en | 96 | 0.844 | 0.013 |
  | hi>hi | 40 | 0.775 | 0.045 |
  | kn>kn (12-page corpus) | 41 | 0.829 | 0.333 |
  | hi>en | 71 | 0.000 | — |
  | kn>en | 70 | 0.000 | — |

  64 of 71 Hindi and 65 of 70 Kannada queries share no token with any English page.
- **NOT COMPUTED:** every system metric (KV-153, KV-097, KV-100, KV-129, latency). There is no
  Gemini or Groq key and no PGVector database in this environment, so nothing could be ingested,
  retrieved or judged. The tables in `research/results/tables/` say so cell by cell.

| Task | Verdict |
|---|---|
| KV-153 | Harness done and tested; system numbers NOT COMPUTED (keys/DB) |
| KV-097 | Harness done and tested; lexical baseline computed; system numbers NOT COMPUTED |
| KV-100 | Judge prompt and harness done; NOT COMPUTED (no answers, no Groq key) |
| KV-129 | Judge prompt and harness done; NOT COMPUTED (no answers, no Groq key) |
| KV-073 | Sheet created with 20 questions; answers and human scores pending |

## Phase 4: notebooks, figures, tables, methodology (KV-054, KV-149, KV-154, KV-164, KV-163, KV-166, KV-165, KV-167)

The notebooks live in `research/notebooks/`. All six were executed in place (`jupyter nbconvert
--to notebook --execute --inplace`) on 2026-12-14 with 0 errors. Shared code is in
`research/scripts/kv_results.py`.

- **KV-054** `01_embedding_clusters`:
  - The code reads vectors from PGVector (`KV_DB_URL`) and runs t-SNE coloured by language and crop
    tag. It also reports two numbers: a silhouette score, and the share of chunks whose nearest
    neighbour is in another language.
  - Gemini embeddings: **NOT COMPUTED** (no database).
  - Computed: a lexical reference, labelled as not Gemini. It uses TF-IDF vectors of 403 pages.
    The silhouette score is 0.169. For every language, the nearest neighbour of 0.000 of pages is
    in another language.
- **KV-149** `02_exp_A` / `03_exp_B` / `04_exp_C`: each loads its cached runs and computes its
  metrics into `kv149_exp_{A,B,C}_metrics.csv`. Every value is NOT COMPUTED (no cached runs).
- **KV-163 / KV-166** `05_comparison_graphs`: the A vs B vs C comparison table,
  `research/results/tables/kv163_kv166_experiment_comparison.csv`, is NOT COMPUTED cell by cell.
- **KV-154 / KV-164** `05_comparison_graphs`: PNGs at 300 dpi in `research/results/figures/`.
  - Drawn from real data: `fig_kv154_dataset_composition.png` and
    `fig_kv164_lexical_baseline_hit_at_k.png`.
  - The system figures (answer quality, hallucination rate, B/C retrieval, cross-language) are not
    drawn while their inputs are NOT COMPUTED. Any older copy is deleted.
  - These system plots were checked on mock data in a scratch copy of the repo; none of that output
    is committed.
- **KV-165** `06_final_analysis`:
  - The H1/H0 verdict and the list of questions where RAG did not help are printed from the data,
    with Holm correction across the 9 comparisons per metric (`kv165_paired_tests_holm.csv`).
    Today both say NOT COMPUTED.
  - The lexical-baseline interpretation is computed.
- **KV-167** `docs/research/methodology_and_limitations.md`: knowledge base, OCR, chunking,
  model versions, experiments, data, metric definitions, run dates and 12 limitations.
- **Fix:** `research/requirements.txt` from Phase 2 pinned `pdfplumber==0.11.11`, which needs
  Pillow 13 and conflicts with the existing `pillow==12.3.0`. It is now pinned to 0.11.10, the
  version the Phase 2 validator actually ran with. Added scikit-learn and psycopg for notebook 01.
  A fresh virtualenv installs the whole file and `pip check` reports no broken requirements.

| Task | Verdict |
|---|---|
| KV-054 | Notebook done; Gemini clusters NOT COMPUTED (no DB); lexical reference computed |
| KV-149 | Notebooks done; metrics NOT COMPUTED (no runs) |
| KV-154 / KV-164 | Notebook done; 2 data figures + 1 reference figure; system figures NOT COMPUTED |
| KV-163 / KV-166 | Comparison table exported; values NOT COMPUTED |
| KV-165 | Notebook done; verdict NOT COMPUTED; baseline interpretation computed |
| KV-167 | Done |
