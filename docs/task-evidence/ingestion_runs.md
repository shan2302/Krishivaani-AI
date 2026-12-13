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
