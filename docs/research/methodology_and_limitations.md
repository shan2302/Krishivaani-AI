# KrishiVaani AI: methodology and limitations (KV-167)

This document describes how KrishiVaani's answers are evaluated, which parts have been run, and
what the results can and cannot show. The detailed experiment design is in
`research/EXPERIMENTS.md`. The code is in `research/scripts/` and `research/notebooks/`.

> **Status, 2026-12-14.** The datasets, the evaluation harness and an offline lexical baseline are
> complete and were run. The **system experiments (A/B/C) have not been run.** The environment
> they were built in had no Gemini API key (embeddings), no Groq API key (answers and judge) and
> no PostgreSQL/PGVector database. Every system metric is therefore marked
> `NOT COMPUTED: <reason>` in the tables and notebooks. No value in this project is estimated or
> illustrative.

## 1. Knowledge base

| Source | File | What is ingested |
|---|---|---|
| ICAR Kharif Agro-Advisories for Farmers 2025 (English) | `docs/agricultural_sources/raw/ICAR/English/ICAR-En-Kharif-Agro-Advisories-for-Farmers-2025.pdf` (310 pages) | PDF text, page by page (PDFBox, visible area only) |
| Same, regional-languages edition: Hindi pages | `docs/agricultural_sources/processed/ICAR_KHARIF_2025_REGIONAL_HI.txt` | Tesseract OCR (hin+eng, 300 dpi) of the 92 pages mapped to Hindi. 89 kept; 3 dropped because less than half their text was Devanagari |
| Same: Kannada pages | `docs/agricultural_sources/processed/ICAR_KHARIF_2025_REGIONAL_KN.txt` | Tesseract OCR (kan+eng) of the 14 pages mapped to Kannada (Karnataka section). 12 kept, 2 dropped |

- **Why OCR for the regional edition:** most Hindi pages use the legacy Kruti Dev font, whose text
  layer reads as Latin characters. The other Hindi and Kannada pages have Unicode text with broken
  conjuncts. Page-to-language mapping and encodings:
  `docs/agricultural_sources/metadata/regional_edition_page_map.csv`.
- **OCR confidence:** mean Tesseract word confidence on the kept pages is 89.9 (Hindi) and 89.3
  (Kannada), from `ocr_quality_report.csv`. The OCR has **not** been reviewed by a person.
- **Chunking** (`DocumentIngestionPipeline`, `application.properties`):
  - each page is split separately with Spring AI `TokenTextSplitter`: chunk size 500 tokens,
    minimum 200 characters, minimum 20 characters to embed;
  - 200 characters of the previous chunk on the same page are prepended to the next one;
  - at most 5,000 chunks per upload.
- **Chunk metadata:** title, source, category, `language` (en/hi/kn), `page`, and `crop` tags
  matched by keyword (`ChunkMetadataTagger`).

## 2. System under test

| Component | Version / setting |
|---|---|
| Backend | Spring Boot 4.1.1, Spring AI 2.0.1, Java 21 |
| Vector store | PostgreSQL + PGVector, table `agricultural_vectors`, HNSW index, cosine distance |
| Embeddings | Google Gemini `gemini-embedding-2-preview`, 1536 dimensions (OpenAI-compatible endpoint) |
| Chat model | `openai/gpt-oss-120b` on Groq, temperature 0.3 |
| Retrieval | K = 4, similarity threshold 0.3; over-fetch 3 × K, drop duplicate chunk texts |
| Language detection | `LanguageDetectionService`: by script (Devanagari → hi, Kannada → kn); the requested language only counts for Latin-script text |

## 3. Experiments

| | Retrieval | Answer language |
|---|---|---|
| **A** LLM only | none | the question's |
| **B** RAG, English chunks | `language = en`, no fallback | the question's |
| **C** Multilingual RAG with metadata filtering | `language = <question language>`; if nothing passes the threshold, retry over all languages | the question's |

- All three run through `POST /api/v1/research/evaluate`, which also returns the retrieved chunks.
- The teammate-built `/api/v1/experiments/*` endpoints are kept, but they cannot be used for this
  comparison. Their "B" filters to the question's script, so it behaves like C, and they return no
  chunks. See `research/EXPERIMENTS.md` section 2.1.
- One run per question per experiment.

## 4. Evaluation data

`docs/research/datasets/eval_{en,hi,kn}.csv`, 100 questions each. They were built and checked in
Phase 2 (`docs/research/datasets/README.md`).

- **English:** 96 answerable questions and 4 unanswerable controls (MSP, PMFBY premium, export
  duty, polyhouse subsidy). Each answerable question has a reference answer and the PDF page it was
  written from. The first 48 questions were re-checked against their pages and corrected; every
  change is logged in `english_corrections_log.csv`.
- **Hindi:** 40 `native_source` questions written from Hindi pages of the regional edition, plus
  60 `machine_translated_needs_review` translations of English questions.
- **Kannada:** 41 `native_source` questions from the Karnataka pages, plus 59
  `machine_translated_needs_review` translations.
- **Validation** (`research/scripts/validate_datasets.py`, run 2026-12-13): every number in every
  reference answer appears on the cited page. That is 89/89 English, 91/91 Hindi and 94/94 Kannada
  answerable rows that contain numbers. A run with 4 injected faults caught all 4.

## 5. Metrics

Full definitions are in `research/EXPERIMENTS.md` section 4. In short:

| Metric | Task | Definition |
|---|---|---|
| precision@K | KV-153 | relevant chunks in the top K ÷ K. Relevant = from the gold file **and** the gold PDF page |
| recall@K | KV-153 | gold pages found ÷ gold pages. One gold page per question, so it **equals the hit rate**. Wilson 95% CI |
| cross-language precision@K and hit@K | KV-097 | retrieval only, K = 1/4/10, directions en>en, hi>hi, kn>kn, hi>en, kn>en, en>hi, en>kn. Paired sign-flip test vs the in-language direction |
| relevance, correctness (1–5) | KV-100 | LLM judge (`research/prompts/judge_answer_v1.txt`) against the reference answer and the gold page text. Bootstrap 95% CI |
| hallucination rate | KV-129 | share of answerable questions whose answer has at least one claim that contradicts, or is not supported by, the evidence. Wilson 95% CI |
| control behaviour | KV-129 | the 4 controls: declined, and stated no figure (`judge_control_v1.txt`) |
| manual scores | KV-073 | `research/results/manual_eval_20.csv`: 20 questions, same rubric, blank for a human evaluator |
| H1 vs H0 | KV-165 | paired tests: sign-flip permutation for scores, exact McNemar for hallucination. Holm-adjusted across the 9 comparisons per metric, alpha = 0.05 |

## 6. What was run, and when

| Run | Date | Result |
|---|---|---|
| Dataset validation | 2026-12-13 | PASS (`docs/research/datasets/validation_report.txt`) |
| Backend tests including the research endpoint | 2026-12-14 | 142 run, 0 failures, 4 skipped (pre-existing) |
| Harness end-to-end check against a local mock server | 2026-12-14 | all steps ran. Mock outputs were discarded and are not results |
| Offline lexical baseline (BM25 over pages) | 2026-12-14 | `research/results/tables/lexical_baseline_page_retrieval.csv`, figure `fig_kv164_lexical_baseline_hit_at_k.png` |
| TF-IDF page clusters (lexical reference for KV-054) | 2026-12-14 | `fig_kv054_tfidf_pages_reference.png` (not Gemini embeddings) |
| Ingestion, Top-K sweep, Experiments A/B/C, LLM judge, embedding clusters | — | NOT COMPUTED: no Gemini/Groq key and no PGVector database |

The lexical baseline, hit@4 (gold page in the top 4), with the random-guess level in brackets:

- Same language: English 0.844 (0.013), Hindi 0.775 (0.045), Kannada 0.829 (0.333).
- Across scripts: Hindi → English 0.000 and Kannada → English 0.000.

64 of 71 Hindi and 65 of 70 Kannada queries share no token with any English page. This is a
reference point, not a KrishiVaani result.

## 7. Limitations

1. **No system results yet.** Nothing here supports or rejects H1. That needs the experiments to be
   run with real keys and an ingested database.
2. **Dataset size.** 100 questions per language; 96 answerable in English, and a single gold page
   per question. Small effects will not reach significance after Holm correction across 9
   comparisons. Per-category results (5–20 questions each) are descriptive only.
3. **Machine-translated questions.** 60 Hindi and 59 Kannada questions are machine translations
   not yet reviewed by native speakers. Unnatural phrasing can lower retrieval and answer quality
   for reasons unrelated to the system. Results are reported separately for native and translated
   rows.
4. **Gold pages of translated questions are English.** A Hindi or Kannada chunk that answers a
   translated question is not credited, because no page-to-page mapping exists between the two
   editions. This can understate Experiment C on translated rows.
5. **One gold page per question.** Recall equals hit rate, and a correct chunk from another page
   (the same advice often appears under several states) counts as irrelevant. Precision@K is a
   lower bound.
6. **LLM as judge.**
   - The default judge is the same model as the generator, which may favour its own style.
   - The judge reads Hindi and Kannada, and its accuracy in those languages is not measured.
   - For Hindi pages in the Kruti Dev font the judge sees only the reference answer, not the page.

   Checks: a different `--judge-model`, and LLM-vs-human agreement on `manual_eval_20.csv` once it
   is scored.
7. **OCR noise.** The regional knowledge base is unreviewed OCR, about 89–90 mean word confidence.
   Doses and numbers in Hindi/Kannada chunks may be wrong even when retrieval is right. Tesseract
   was seen to misread Hindi digits (for example 1 → 4), which is why reference answers take
   numbers from the PDF text layer, not from OCR.
8. **Small Kannada corpus.** Only 12 Kannada pages, all from the Karnataka section. Kannada
   retrieval is easy by construction (random hit@4 = 0.333), and Kannada questions about other
   states can only be answered from English chunks.
9. **Questions written from page wording.** This favours keyword overlap. The lexical baseline's
   same-language scores are therefore optimistic, and embedding retrieval may look better on these
   questions than on real farmer queries.
10. **Single source family.** All content is one ICAR advisory (Kharif 2025). The results say
    nothing about other seasons, other publishers, or questions outside the advisory (only 4
    controls test that).
11. **Non-determinism.** One run per question at temperature 0.3, with no repeat runs. Gemini and
    Groq model behaviour can change over time; each raw record stores the configured model names
    and a timestamp.
12. **Text only.** Speech input (STT word error rate) is outside these experiments.
