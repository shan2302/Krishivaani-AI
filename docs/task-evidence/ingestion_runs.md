# Ingestion runs (KV-094 / KV-095)

Run sections below are appended by `research/scripts/ingest_sources.py`. Every count in a
run section was read from the database by that script during the run; nothing is typed in
by hand.

## Status on 2026-12-13: live ingestion NOT COMPUTED

- **Live run against the backend: NOT COMPUTED.** Embedding needs the Gemini API key, which
  is not available in the build environment, so no chunks were embedded or stored.
- Database counts read on 2026-12-13 from the local pgvector database
  (`agricultural_vectors` / `agricultural_documents`): vectors_total = 0, documents_total = 0.
  These are the "before" counts for the first real run.

### Inputs prepared for the run

| Task | File | How it was produced |
|---|---|---|
| KV-094 (Hindi) | `docs/agricultural_sources/processed/ICAR_KHARIF_2025_REGIONAL_HI.txt` | Tesseract OCR (`hin+eng`, 300 dpi) of the 92 Hindi pages in `regional_edition_page_map.csv`; 3 boundary pages left out (target-script share < 0.5), 89 kept |
| KV-095 (Kannada) | `docs/agricultural_sources/processed/ICAR_KHARIF_2025_REGIONAL_KN.txt` | Tesseract OCR (`kan+eng`, 300 dpi) of the 14 Karnataka pages; 2 boundary pages left out, 12 kept |

Per-page OCR confidence and script share: `docs/agricultural_sources/processed/ocr_quality_report.csv`
(median page confidence of kept pages: Hindi 89.9, Kannada 89.1; status `ocr_unreviewed`).
The OCR text has not been proof-read: numbers, doses and variety codes must be checked against
the PDF page before they are used as reference answers.

### What the ingestion pipeline produces from these files (offline, no database)

Measured with `DocumentIngestionPipelineRealPdfEvidenceTest` (`-Dkv.evidence=true`), which runs the
production pipeline settings (chunk size 500 tokens, overlap 200 chars, cap 5000 chunks) with a mocked
vector store. These are pipeline outputs, not database counts.

| File | Pages | Chunks | Language tag (auto-detected) | Distinct crops tagged |
|---|---|---|---|---|
| English PDF | 302 | 599 | en = 599 | 36 crops |
| Hindi OCR text | 89 | 653 | hi = 653 | 30 crops |
| Kannada OCR text | 12 | 120 | kn = 119, en = 1 | 20 crops |

`ingest_sources.py` passes `language` explicitly (`en` / `hi` / `kn`), so on upload every chunk of a
file gets that file's language. The one Kannada chunk detected as `en` is therefore stored as `kn`.

### How to run it

```bash
# backend running with GEMINI/GROQ keys and an ADMIN user
KV_ADMIN_EMAIL=... KV_ADMIN_PASSWORD=... \
PGHOST=localhost PGUSER=postgres PGPASSWORD=postgres PGDATABASE=krishivaani \
python research/scripts/ingest_sources.py --base-url http://localhost:8080
```

## Run on 2026-12-14T17:22:56Z

- Backend: `http://localhost:8080`
- Before:
  - `vectors_total`: `596`
  - `vectors_by_language`: `<none>=4; en=592`
  - `vectors_by_title`: `Drip Irrigation for Cotton=1; ICAR Kharif Agro-Advisories for Farmers 2025=592; Paddy Blast Disease=1; Soil pH Correction=1; Wheat Rust Control=1`
  - `documents_total`: `6`
- Uploads:
  - `KV-094` `ICAR_KHARIF_2025_REGIONAL_HI.txt` (`language=hi`): `{"error": "HTTP 422: {\"status\":422,\"error\":\"Unprocessable Entity\",\"message\":\"Failed to embed or store chunks in PgVector for document: ICAR Kharif Agro-Advisories for Farmers 2025 - Hindi (regional edition, OCR)\",\"details\":[],\"path\":\"/api/v1/knowledge/upload\",\"timestamp\":\"2026-12-14T22:52:49.4101769\"}"}`
  - `KV-095` `ICAR_KHARIF_2025_REGIONAL_KN.txt` (`language=kn`): `{"error": "HTTP 422: {\"status\":422,\"error\":\"Unprocessable Entity\",\"message\":\"Failed to embed or store chunks in PgVector for document: ICAR Kharif Agro-Advisories for Farmers 2025 - Kannada (regional edition, OCR)\",\"details\":[],\"path\":\"/api/v1/knowledge/upload\",\"timestamp\":\"2026-12-14T22:52:54.9544483\"}"}`
- After:
  - `vectors_total`: `596`
  - `vectors_by_language`: `<none>=4; en=592`
  - `vectors_by_title`: `Drip Irrigation for Cotton=1; ICAR Kharif Agro-Advisories for Farmers 2025=592; Paddy Blast Disease=1; Soil pH Correction=1; Wheat Rust Control=1`
  - `documents_total`: `8`

## Run on 2026-12-14T17:26:52Z

- Backend: `http://localhost:8080`
- Before:
  - `vectors_total`: `596`
  - `vectors_by_language`: `<none>=4; en=592`
  - `vectors_by_title`: `Drip Irrigation for Cotton=1; ICAR Kharif Agro-Advisories for Farmers 2025=592; Paddy Blast Disease=1; Soil pH Correction=1; Wheat Rust Control=1`
  - `documents_total`: `8`
- Uploads:
  - `KV-094` `ICAR_KHARIF_2025_REGIONAL_HI.txt` (`language=hi`): `{"error": "HTTP 422: {\"status\":422,\"error\":\"Unprocessable Entity\",\"message\":\"Failed to embed or store chunks in PgVector for document: ICAR Kharif Agro-Advisories for Farmers 2025 - Hindi (regional edition, OCR)\",\"details\":[],\"path\":\"/api/v1/knowledge/upload\",\"timestamp\":\"2026-12-14T22:56:44.9933692\"}"}`
  - `KV-095` `ICAR_KHARIF_2025_REGIONAL_KN.txt` (`language=kn`): `{"error": "HTTP 422: {\"status\":422,\"error\":\"Unprocessable Entity\",\"message\":\"Failed to embed or store chunks in PgVector for document: ICAR Kharif Agro-Advisories for Farmers 2025 - Kannada (regional edition, OCR)\",\"details\":[],\"path\":\"/api/v1/knowledge/upload\",\"timestamp\":\"2026-12-14T22:56:51.3178313\"}"}`
- After:
  - `vectors_total`: `596`
  - `vectors_by_language`: `<none>=4; en=592`
  - `vectors_by_title`: `Drip Irrigation for Cotton=1; ICAR Kharif Agro-Advisories for Farmers 2025=592; Paddy Blast Disease=1; Soil pH Correction=1; Wheat Rust Control=1`
  - `documents_total`: `10`

## Run on 2026-12-14T17:36:41Z

- Backend: `http://localhost:8080`
- Before:
  - `vectors_total`: `596`
  - `vectors_by_language`: `<none>=4; en=592`
  - `vectors_by_title`: `Drip Irrigation for Cotton=1; ICAR Kharif Agro-Advisories for Farmers 2025=592; Paddy Blast Disease=1; Soil pH Correction=1; Wheat Rust Control=1`
  - `documents_total`: `5`
- Uploads:
  - `KV-094` `ICAR_KHARIF_2025_REGIONAL_HI.txt` (`language=hi`): `{"error": "HTTP 422: {\"status\":422,\"error\":\"Unprocessable Entity\",\"message\":\"Failed to embed or store chunks in PgVector for document: ICAR Kharif Agro-Advisories for Farmers 2025 - Hindi (regional edition, OCR)\",\"details\":[],\"path\":\"/api/v1/knowledge/upload\",\"timestamp\":\"2026-12-14T23:06:34.8011567\"}"}`
  - `KV-095` `ICAR_KHARIF_2025_REGIONAL_KN.txt` (`language=kn`): `{"error": "HTTP 422: {\"status\":422,\"error\":\"Unprocessable Entity\",\"message\":\"Failed to embed or store chunks in PgVector for document: ICAR Kharif Agro-Advisories for Farmers 2025 - Kannada (regional edition, OCR)\",\"details\":[],\"path\":\"/api/v1/knowledge/upload\",\"timestamp\":\"2026-12-14T23:06:39.8577369\"}"}`
- After:
  - `vectors_total`: `596`
  - `vectors_by_language`: `<none>=4; en=592`
  - `vectors_by_title`: `Drip Irrigation for Cotton=1; ICAR Kharif Agro-Advisories for Farmers 2025=592; Paddy Blast Disease=1; Soil pH Correction=1; Wheat Rust Control=1`
  - `documents_total`: `7`

## Update on 2026-12-15 (Neon PGVector Live State & Daily Quota Check)

- **Root Cause & Fix Applied:** Initial uploads returned `HTTP 422` because Spring AI's default `TokenCountBatchingStrategy` packed >100 short chunks per embedding request (exceeding Gemini's per-request limit) and hit Groq/Gemini TPM `429` limits. Updated [SpringAIConfig.java](../../backend/src/main/java/com/example/krishivaanibackend/config/SpringAIConfig.java) to sub-batch embeddings (`MAX_EMBEDDING_BATCH_DOCS = 20`) and retry `429` responses outside OkHttp.
- **Verified Neon PostgreSQL State (`2026-12-15`):**
  - `agricultural_documents`: `5` rows (4 seeded baseline docs + `ICAR Kharif Agro-Advisories for Farmers 2025`; transient failed-upload document rows cleaned).
  - `agricultural_vectors`: `596` vectors (`<none>=4` seed docs, `en=592` ICAR Kharif 2025 English chunks).
- **Hindi (`KV-094`, 653 chunks) & Kannada (`KV-095`, 120 chunks) Blocker:**
  - `gemini-embedding-2-preview` Free Tier daily quota (`generativelanguage.googleapis.com/embed_content_free_tier_requests`, limit `1,000` requests/day) is currently exhausted (`HTTP 429` daily quota probe).
  - Live `hi`/`kn` vector ingestion remains `NOT COMPUTED` until the daily Gemini embedding quota resets or a billing-enabled `GEMINI_API_KEY` is configured.

## Run on 2026-12-14T19:56:15Z

- Backend: `http://localhost:8080`
- Before:
  - `vectors_total`: `596`
  - `vectors_by_language`: `<none>=4; en=592`
  - `vectors_by_title`: `Drip Irrigation for Cotton=1; ICAR Kharif Agro-Advisories for Farmers 2025=592; Paddy Blast Disease=1; Soil pH Correction=1; Wheat Rust Control=1`
  - `documents_total`: `5`
- Uploads:
  - `KV-095` `ICAR_KHARIF_2025_REGIONAL_KN.txt` (`language=kn`): `{"error": "HTTP 422: {\"status\":422,\"error\":\"Unprocessable Entity\",\"message\":\"Failed to embed or store chunks in PgVector for document: ICAR Kharif Agro-Advisories for Farmers 2025 - Kannada (regional edition, OCR)\",\"details\":[],\"path\":\"/api/v1/knowledge/upload\",\"timestamp\":\"2026-12-15T01:26:07.3587499\"}"}`
  - `KV-094` `ICAR_KHARIF_2025_REGIONAL_HI.txt` (`language=hi`): `{"error": "HTTP 422: {\"status\":422,\"error\":\"Unprocessable Entity\",\"message\":\"Failed to embed or store chunks in PgVector for document: ICAR Kharif Agro-Advisories for Farmers 2025 - Hindi (regional edition, OCR)\",\"details\":[],\"path\":\"/api/v1/knowledge/upload\",\"timestamp\":\"2026-12-15T01:26:13.8929613\"}"}`
- After:
  - `vectors_total`: `596`
  - `vectors_by_language`: `<none>=4; en=592`
  - `vectors_by_title`: `Drip Irrigation for Cotton=1; ICAR Kharif Agro-Advisories for Farmers 2025=592; Paddy Blast Disease=1; Soil pH Correction=1; Wheat Rust Control=1`
  - `documents_total`: `7`

## Run on 2026-12-14T20:07:32Z

- Backend: `http://localhost:8080`
- Before:
  - `vectors_total`: `596`
  - `vectors_by_language`: `<none>=4; en=592`
  - `vectors_by_title`: `Drip Irrigation for Cotton=1; ICAR Kharif Agro-Advisories for Farmers 2025=592; Paddy Blast Disease=1; Soil pH Correction=1; Wheat Rust Control=1`
  - `documents_total`: `5`
- Uploads:
  - `KV-095` `ICAR_KHARIF_2025_REGIONAL_KN.txt` (`language=kn`): `{"documentId": 29, "title": "ICAR Kharif Agro-Advisories for Farmers 2025 - Kannada (regional edition, OCR)", "chunksStored": 120}`
  - `KV-094` `ICAR_KHARIF_2025_REGIONAL_HI.txt` (`language=hi`): `{"documentId": 30, "title": "ICAR Kharif Agro-Advisories for Farmers 2025 - Hindi (regional edition, OCR)", "chunksStored": 653}`
- After:
  - `vectors_total`: `1369`
  - `vectors_by_language`: `<none>=4; en=592; hi=653; kn=120`
  - `vectors_by_title`: `Drip Irrigation for Cotton=1; ICAR Kharif Agro-Advisories for Farmers 2025=592; ICAR Kharif Agro-Advisories for Farmers 2025 - Hindi (regional edition, OCR)=653; ICAR Kharif Agro-Advisories for Farmers 2025 - Kannada (regional edition, OCR)=120; Paddy Blast Disease=1; Soil pH Correction=1; Wheat Rust Control=1`
  - `documents_total`: `7`
