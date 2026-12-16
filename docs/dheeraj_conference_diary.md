# KrishiVaani-AI — Guide Conference Diary (Dheeraj)

## Student Details

| Field | Details |
|---|---|
| Student Name | S A Dheeraj |
| Project | KrishiVaani-AI |
| Student Role | Database, Knowledge Base & Research Evaluation |
| Academic Year | 26-27 |
| Department | ISE |
| Institution | RVITM |
| Guide Name | Dr Surbhi Agrawal |
| Guide Designation | HoD & Professor |

---

## Purpose of the Diary

This document maintains a chronological record of guide conferences, project reviews, technical progress, guide feedback, decisions, and action items for S A Dheeraj's contributions to **KrishiVaani-AI**, aligned with the team diary format in [guide_conference_diary.md](guide_conference_diary.md). All recorded work entries reflect verified repository deliverables and experimental checks without fabricating meeting dates or external feedback.

---

## Review 1 (Weeks 1–2: Sources, Schema, PGVector & Research Environment)

### Review Details
- **Review:** Review 1 (Problem Definition, Literature, Data & Database Design)
- **Student:** S A Dheeraj
- **Project:** KrishiVaani-AI
- **Date / Mode:** `[To be filled after official Review 1 sign-off]`
- **Guide:** Dr Surbhi Agrawal

### Work Completed Before Review 1
- **KV-003:** Identified verified primary agricultural source documents (`ICAR_KHARIF_2025_EN`, `ICAR_KHARIF_2025_REGIONAL`) and started `docs/agricultural_sources/metadata/documents.json` and `verification_log.csv`.
- **KV-010 / KV-032 / KV-033 / KV-034:** Set up PostgreSQL development database, designed ER schema (`docs/database/postgresql_schema_design.md`, `schema_draft.sql`), created user/document/metadata/query tables, and enabled PGVector (`vector(1536)`).
- **KV-020:** Researched multilingual embedding models for PGVector (`docs/research/multilingual_embedding_models_pgvector.md`).
- **KV-021:** Set up Python research environment (`research/requirements.txt`, `research/scripts/test_environment.py`).
- **KV-024:** Prepared initial raw English agricultural question dataset (`docs/research/datasets/raw_english_agricultural_questions.csv`).

### Guide Feedback & Action Items
- `[ ]` `[Record official Review 1 date and guide feedback]`
- Proceed to PDF ingestion pipeline, overlap chunking, chunk metadata tagging, and RAG context integration (`KV-046`–`KV-053`, `KV-069`–`KV-072`).

---

## Review 2 (Weeks 3–4: Knowledge Base Ingestion, Metadata Filtering & RAG Retrieval)

### Review Details
- **Review:** Review 2 (Database, RAG Retrieval & Grounded Citations)
- **Student:** S A Dheeraj
- **Project:** KrishiVaani-AI
- **Date / Mode:** `[To be filled after official Review 2 sign-off]`
- **Guide:** Dr Surbhi Agrawal

### Work Completed by Dheeraj (Weeks 3–4)
- **KV-047 / KV-048 / KV-049:** Replaced single-document Tika PDF reading with page-level PDFBox + `VisibleAreaTextStripper` in `DocumentIngestionPipeline.java`, added 200-character same-page overlap, enforced `max-num-chunks=5000`, and implemented `ChunkMetadataTagger` (`page`, `language`, normalized `crop`, `category`, `source`).
- **KV-050 / KV-051 / KV-052 / KV-053 / KV-072:** Integrated Gemini `gemini-embedding-2-preview` (1536 dims) with PGVector HNSW cosine similarity (`agricultural_vectors`), built `MetadataFilter` (`language AND crop AND category`) with language-only cross-lingual fallback, and verified with `ChunkMetadataTaggerTest`, `DocumentIngestionPipelineChunkingTest`, `RagServiceMetadataFilterTest`, and `PgVectorMetadataFilterIntegrationTest`.
- **KV-069 / KV-070:** Verified RAG context block assembly (`RagService.generateAnswerFromDocs`) and grounded citation payloads (`SourceCitationDTO`).
- **KV-071:** Built `research/scripts/topk_sweep.py` to sweep `K = 3, 5, 8, 10` against `/api/v1/knowledge/search`.

### Guide Feedback & Action Items
- `[ ]` `[Record official Review 2 feedback after team presentation (KV-088)]`
- Complete regional OCR extraction, Hindi/Kannada ingestion, and 100-question evaluation datasets (`KV-094`, `KV-095`, `KV-099`, `KV-150`–`KV-152`).

---

## Review 3 (Weeks 5–6: Multilingual Corpus, OCR Preparation & PGVector Tuning)

### Review Details
- **Review:** Review 3 (Complete MVP, Multilingual & Voice Pipeline)
- **Student:** S A Dheeraj
- **Project:** KrishiVaani-AI
- **Date / Mode:** `[To be filled after official Review 3 sign-off]`
- **Guide:** Dr Surbhi Agrawal

### Work Completed by Dheeraj (Weeks 5–6)
- **KV-046 / KV-133:** Collected and SHA-256/PDF-verified 20+ official agricultural documents (`ICAR`, `UAS Bangalore`, `PAU`, `ICAR-CICR`, `ICAR-CRRI`, `ICAR-CRIDA`, `ICRISAT`, `IMD`) in `docs/agricultural_sources/metadata/verification_log.csv` and `documents.json`.
- **KV-094 / KV-095:** Prepared `regional_edition_page_map.csv`, extracted clean Unicode text via Tesseract OCR (`prepare_regional_sources.py` → `ICAR_KHARIF_2025_REGIONAL_HI.txt` & `_KN.txt`, `ocr_quality_report.csv`), and ingested EN/HI/KN vectors into Neon PGVector via `POST /api/v1/knowledge/upload`.
- **KV-096 / KV-128 / KV-134:** Verified `docker-compose.yml` (`pgvector/pgvector:pg16`), documented HNSW vs. IVFFlat selection in `docs/database/hnsw_index_notes.md`, and recorded live HNSW `ef_search` latency/recall benchmarks on Neon PGVector.

### Guide Feedback & Action Items
- `[ ]` `[Record official Review 3 feedback after presentation (KV-136)]`
- Execute Experiments A, B, and C across EN/HI/KN datasets and finalize notebooks, graphs, and presentation slides.

---

## Final Review (Weeks 7–8: Multilingual Datasets, Experiment A/B/C Evaluation, Notebooks & Presentation)

### Review Details
- **Review:** Final Review (Experimental Evaluation, Analysis & Viva)
- **Student:** S A Dheeraj
- **Project:** KrishiVaani-AI
- **Date / Mode:** `[To be filled after official Final Review / Viva (KV-195 / KV-199)]`
- **Guide:** Dr Surbhi Agrawal

### Work Completed by Dheeraj (Weeks 7–8)
- **KV-150 / KV-151 / KV-152 / KV-099:** Corrected and expanded `eval_en.csv` (`100` rows, `96` answerable + `4` unanswerable controls) and authored `eval_hi.csv` (`100` rows: `40` native + `60` translated) and `eval_kn.csv` (`100` rows: `41` native + `59` translated), passing `validate_datasets.py` and `validate_english_dataset.py`.
- **KV-073 / KV-097 / KV-100 / KV-129 / KV-153:** Built additive evaluation API (`ResearchEvaluationController` `/api/v1/research/{evaluate,retrieve}`), experiment harness (`research/scripts/run_experiments.py`), LLM judge prompts, and lexical BM25 baseline (`lexical_baseline.py`), and executed live evaluations against Neon PGVector + Groq `openai/gpt-oss-120b`.
- **KV-054 / KV-149 / KV-154 / KV-163–KV-167:** Executed Jupyter notebooks (`01_embedding_clusters.ipynb` through `06_final_analysis.ipynb`), generated Matplotlib figures and CSV comparison tables, performed paired Holm-corrected statistical tests, and documented methodology and limitations in `docs/research/methodology_and_limitations.md`.
- **KV-013 / KV-186–KV-189:** Created the project presentation deck (`docs/KrishiVaani_AI_Presentation.pptx`) covering architecture, live UI screenshots, Experiment A/B/C results, limitations, future scope, and conclusion.

### Final Sign-off
- `[ ]` `[Update after Final Review / Viva (KV-195 / KV-199) with examiner remarks and final date]`
