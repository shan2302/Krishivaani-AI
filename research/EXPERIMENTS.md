# KrishiVaani AI: Experiments A, B and C

Tasks: KV-153 (precision/recall@K), KV-100 (relevance and correctness), KV-129 (hallucination
rate), KV-073 (manual evaluation sheet), KV-097 (HI↔EN cross-language precision@K).

**Status, 2026-12-14:** the harness is built and tested, but **no experiment numbers have been
computed for the KrishiVaani system yet.** This environment has no Gemini or Groq API key and no
running PostgreSQL/PGVector database. Every cell of the system tables in `results/tables/`
therefore says `NOT COMPUTED: <reason>`. The only real numbers so far come from the offline lexical
baseline in section 7, which is not the KrishiVaani system.

---

## 1. Research question and hypotheses

From `docs/Research_Question_Objectives_scope.md`, section 9:

- **H1:** A multilingual RAG system gives more accurate, relevant and grounded agricultural answers,
  with fewer hallucinations, than an LLM-only system.
- **H0:** There is no significant difference in answer quality, accuracy, relevance or hallucination
  rate between the LLM-only approach and the RAG approach.

## 2. The three systems

All three use the same chat model: `openai/gpt-oss-120b` via Groq, temperature 0.3, from
`backend/src/main/resources/application.properties`. In all three the answer is requested in the
**question's language** (`LanguageDetectionService.detect`), so only the retrieval differs.

| | Name | Retrieval | Prompt |
|---|---|---|---|
| **A** | LLM only | none | language instruction + question (same as `POST /api/v1/experiments/llm-only`) |
| **B** | RAG, English chunks | top-K chunks with `language = en`; no cross-lingual fallback | production RAG prompt (`RagService.generateAnswerFromDocs`) |
| **C** | Multilingual RAG with metadata filtering | top-K chunks with `language = <question language>`; if none pass the threshold, the search is repeated over all languages (production chat behaviour) | production RAG prompt |

Retrieval settings for B and C are the production ones: K = 4, similarity threshold 0.3 (Spring AI
keeps chunks with cosine distance < 1 − 0.3). The search over-fetches 3 × K candidates and drops
duplicate chunk texts. Embeddings: Gemini `gemini-embedding-2-preview`, 1536 dimensions.

### 2.1 Why the harness does not use `/api/v1/experiments/*`

Those endpoints, added by a teammate in `13398d5`, are left unchanged. Two things stop them from
supporting these metrics:

1. **B and C retrieve the same chunks.** `/api/v1/experiments/rag` calls
   `ragService.answerWithCitations(question, "en")`. Inside, `LanguageDetectionService.detect(text,
   requested)` decides the language **from the question's script first**; the requested `"en"` only
   counts for Latin-script text. So for a Hindi or Kannada question, "B" filters to `hi`/`kn`
   chunks with the cross-lingual fallback, which is exactly what C does. For an English question,
   both use `en`. Run as they are, B and C cannot be told apart.
2. **No citations are returned.** The response is an `ExperimentLog`
   (`retrievedDocCount`, no chunk list), so precision/recall@K cannot be computed from it.

The fix is **additive**. No existing endpoint, prompt or chat behaviour changes:

- `RagService.retrieveOrThrow(...)`: the existing `retrieve(...)` logic, but throwing on a
  vector-store failure instead of returning an empty list. Without this an embedding outage would
  be recorded as "nothing relevant found" and silently lower the scores. `retrieve(...)` now
  wraps it, with the same try/catch as before.
- `RagService.answerFromDocuments(query, language, docs)`: the production prompt over a given
  context.
- `ResearchEvaluationService` and `ResearchEvaluationController`:
  - `POST /api/v1/research/evaluate` `{question, language, mode: A|B|C}` returns the answer,
    citations (title, language, page, chunkId, score), the language filter used, whether the
    fallback was used, and latency.
  - `POST /api/v1/research/retrieve` is retrieval only, used for KV-097.
  - Both need a logged-in user. `SecurityConfig` is unchanged; its `anyRequest().authenticated()`
    rule already covers them.
- Tests: `ResearchEvaluationServiceTest`, `ResearchEvaluationControllerTest`,
  `RagServiceResearchHooksTest`. Full backend suite on 2026-12-14: 142 run, 0 failures, 4 skipped.
  The 4 skipped tests were already there and need the real PDF.

## 3. Data

`docs/research/datasets/eval_{en,hi,kn}.csv` (Phase 2; checked by `research/scripts/validate_datasets.py`):

| file | rows | answerable | native_source | machine_translated_needs_review |
|---|---|---|---|---|
| eval_en.csv | 100 | 96 (4 controls) | 100 | 0 |
| eval_hi.csv | 100 | 100 | 40 (regional edition pages) | 60 (from ENQ rows) |
| eval_kn.csv | 100 | 100 | 41 (regional edition pages) | 59 (from ENQ rows) |

**Gold page:** each answerable row cites one PDF page (`source_page_or_section = "PDF page N"`).
It maps to a knowledge-base file through the chunk title that `research/scripts/ingest_sources.py`
writes:

- `ICAR_KHARIF_2025_EN` → the English PDF chunks; `page` is the 1-based PDF page.
- `ICAR_KHARIF_2025_REGIONAL` → the Hindi or Kannada OCR text chunks; `page` comes from the
  `[[page:N]]` markers, which are regional-edition PDF pages.

The 4 English controls (ENQ049, ENQ050, ENQ099, ENQ100) have no answer in the sources. They are
judged only on whether the system declines to answer.

## 4. Metrics

### 4.1 KV-153: precision@K and recall@K (B and C)

A retrieved chunk is **relevant** when it comes from the gold file and its `page` equals the gold
page.

- **precision@K** = relevant chunks in the top K ÷ K. The denominator is K even when fewer than K
  chunks pass the threshold.
- **recall@K** = gold pages found in the top K ÷ gold pages. Every question has exactly one gold
  page, so **recall@K equals hit@K**: the share of questions with at least one relevant chunk in the
  top K. It is reported once, labelled `recall_at_k_(=hit_rate)`, with a Wilson 95% interval.
- **MRR**, the share of chunks taken from the gold file, mean chunks returned, and the number of
  cross-lingual fallbacks are reported alongside.
- Hindi and Kannada results are split by row origin. A translated row's gold page is the English
  page, so C (which searches Hindi/Kannada chunks first) only gets credit after a fallback. Any
  equivalent regional page is not credited, because no page-to-page mapping exists.

### 4.2 KV-097: cross-language precision@K

`run_experiments.py crosslang` sends retrieval-only calls with K = 10 and no fallback, reported at
K = 1, 4 and 10 (`results/tables/kv097_crosslang_precision_at_k.csv`). Directions are written as
query language > chunk language:

| direction | queries | gold |
|---|---|---|
| en>en | 96 English answerable rows | own page |
| hi>hi, kn>kn | native rows (40 / 41) | own regional page |
| hi>en, kn>en | translated rows, plus native rows that have an English parallel (71 / 70) | page of the English parallel |
| en>hi, en>kn | the English parallel question of native rows that have one (11 / 11) | regional page of the native row |

`kv097_crosslang_paired.csv` compares precision@4 on the **same rows**: hi>en against en>en, and
en>hi against hi>hi, with a two-sided paired sign-flip permutation test (10,000 draws, seed 0).

### 4.3 KV-100 and KV-129: relevance, correctness and hallucination (LLM judge)

`run_experiments.py judge` grades every answer with an LLM judge through the Groq API (default
`openai/gpt-oss-120b`; `--judge-model` changes it). The prompts are saved verbatim:

- `research/prompts/judge_answer_v1.txt`: relevance 1–5, correctness 1–5 against the reference
  answer, `hallucination` true/false, `abstained` true/false, plus a list of unsupported claims.
- `research/prompts/judge_control_v1.txt`: for the 4 controls, `abstained` and `hallucination`
  (a figure stated as fact).

The judge's evidence is the reference answer plus the visible text of the gold page. This is the
same extraction as `validate_datasets.py`. Hindi pages in the legacy Kruti Dev font are left out of
the evidence and marked as such, because their text layer reads as Latin noise.

Each judge record stores the raw judge output, prompt version, model and evidence source.

Reported per language and experiment (`results/tables/kv100_kv129_answer_quality.csv`):

- **relevance and correctness:** mean, with a bootstrap 95% CI (10,000 resamples, seed 0).
- **hallucination rate:** answers judged `hallucination = true` ÷ answerable questions judged,
  with a Wilson 95% CI.
- **abstention rate**, and controls declined correctly.

**H1 vs H0** (`results/tables/experiment_paired_tests.csv`): paired over the same questions for
B vs A, C vs A and C vs B.

- Correctness and relevance differences: sign-flip permutation p-value.
- Hallucination: exact McNemar test.
- The significance level is 0.05. There are 9 comparisons per metric (3 languages × 3 pairs), so
  `06_final_analysis` (Phase 4) applies Holm correction.

### 4.4 KV-073: manual evaluation sheet

`results/manual_eval_20.csv` holds 20 answerable questions: 7 English, 7 Hindi, 6 Kannada. They are
drawn with seed 73, round-robin over categories, with at least 2 native-source rows each for Hindi
and Kannada.

- Each row has the question, the reference answer and the source page.
- The answer columns for A, B and C are filled from the raw cache once `answers` has run; until
  then they say `NOT COMPUTED`.
- The score columns `relevance_*_1to5`, `correctness_*_1to5` and `hallucination_*_0or1`, plus the
  evaluator and date columns, are **blank, for a human evaluator.** Use the rubric in
  `judge_answer_v1.txt`, so manual and LLM-judge scores can be compared.
- Re-run `manual-sheet` after `answers`. Scores already entered are **not** kept, so fill the sheet
  only after the final run.

### 4.5 Latency

`totalLatencyMs` and `retrievalLatencyMs` are measured inside the backend. They are reported as
mean, median and p95 (`results/tables/experiment_latency_ms.csv`).

## 5. How to run

From the project root, with the backend running and the sources ingested
(`research/scripts/ingest_sources.py`, needs `GEMINI_API_KEY` in the backend):

```bash
export KV_EVAL_EMAIL=...  KV_EVAL_PASSWORD=...   # any registered user
export GROQ_API_KEY=...                           # only for the judge step
python research/scripts/run_experiments.py answers      # 300 questions x 3 experiments = 900 calls
python research/scripts/run_experiments.py crosslang    # 340 retrieval-only calls
python research/scripts/run_experiments.py judge        # 900 judge calls
python research/scripts/run_experiments.py metrics
python research/scripts/run_experiments.py manual-sheet
python research/scripts/lexical_baseline.py             # offline, no keys
```

Calls back off exponentially on 429, 5xx or network errors, honouring `Retry-After` (`--retries`,
`--pause`). Every call is appended to `results/raw/*.jsonl`. A re-run skips keys that already have
an `ok` record and retries the errors, so an interrupted run continues where it stopped. Each record
stores the git commit, base URL, configured chat and embedding models, and a timestamp.

Before committing, the harness was checked end to end against a local mock server in a scratch
copy of the repo: 108 answers, 340 retrieval calls, 108 judge calls, one injected 503 that was
retried, a re-run that skipped every cached key, and all tables. Nothing from that mock run is in
`results/`.

## 6. Results for the KrishiVaani system

| table | status |
|---|---|
| `kv153_retrieval_precision_recall.csv` | NOT COMPUTED: no Gemini key / database, so nothing ingested and no retrieval run |
| `kv097_crosslang_precision_at_k.csv`, `kv097_crosslang_paired.csv` | NOT COMPUTED: same reason |
| `kv100_kv129_answer_quality.csv`, `experiment_paired_tests.csv` | NOT COMPUTED: no answers and no Groq key for the judge |
| `experiment_latency_ms.csv` | NOT COMPUTED: no answers |
| `manual_eval_20.csv` | questions chosen; answers NOT COMPUTED; scores blank for the evaluator |

## 7. Offline lexical baseline (computed)

`research/scripts/lexical_baseline.py` ranks **whole pages** with BM25 (k1 = 1.5, b = 0.75;
tokens are runs of Unicode letters, marks and digits, lowercased). It uses the same queries and
gold pages as section 4.2. Corpora:

- English PDF: visible text of 310 pages.
- Hindi OCR text: 89 pages.
- Kannada OCR text: 12 pages.

`random_hit@K` = K ÷ pages in the corpus. Run on 2026-12-14, from
`results/tables/lexical_baseline_page_retrieval.csv`:

| direction | n | pages | P@1 | hit@4 | random hit@4 | hit@10 | MRR | queries sharing no term with any page |
|---|---|---|---|---|---|---|---|---|
| en>en | 96 | 310 | 0.708 | 0.844 | 0.013 | 0.938 | 0.790 | 0 |
| hi>hi | 40 | 89 | 0.525 | 0.775 | 0.045 | 0.875 | 0.653 | 0 |
| kn>kn | 41 | 12 | 0.439 | 0.829 | 0.333 | 1.000 | 0.638 | 0 |
| hi>en | 71 | 310 | 0.000 | 0.000 | 0.013 | 0.000 | 0.002 | 64 |
| kn>en | 70 | 310 | 0.000 | 0.000 | 0.013 | 0.000 | 0.001 | 65 |
| en>hi | 11 | 89 | 0.000 | 0.091 | 0.045 | 0.091 | 0.054 | 0 |
| en>kn | 11 | 12 | 0.182 | 0.455 | 0.333 | 0.545 | 0.313 | 0 |

How to read it:

- Keyword matching cannot cross scripts. 64 of 71 Hindi and 65 of 70 Kannada queries share no
  token at all with any English page. The 12 that do share only digits or a Latin abbreviation left
  in the question (for example "2025", "NPK", "BLB", "FAW"). This is the gap that
  multilingual embeddings in C (and B for Hindi/Kannada questions) have to close, and the figure
  KV-097 will compare against.
- Same-language numbers are an **upper-leaning** reference. The questions were written from the
  wording of their gold pages, which favours keyword overlap.
- The Kannada corpus has only 12 pages, so its hit@K should be read against its random hit@K.

## 8. Threats to validity

1. **Self-judging.** The default judge is the same model as the generator, which may favour its
   own answers. A different `--judge-model` and the manual sheet (KV-073) are the checks; report
   LLM-vs-human agreement once the sheet is scored.
2. **Translated rows' gold pages are English.** This can understate C on translated rows, which is
   why results are split by origin (section 4.1).
3. **One gold page per question.** Recall equals hit rate. A chunk from another page that also
   answers the question is counted as not relevant.
4. **OCR noise.** The Hindi and Kannada chunks come from unreviewed Tesseract OCR
   (`docs/agricultural_sources/processed/ocr_quality_report.csv`). Retrieval and answers on them
   are bounded by OCR quality.
5. **Machine-translated questions** (`machine_translated_needs_review`) have not had native review.
6. **Answer language.** All modes answer in the question's language. The model's Hindi or Kannada
   fluency affects all three equally, but it does affect the absolute scores.
7. **One run per question at temperature 0.3.** Repeat runs are not averaged.
