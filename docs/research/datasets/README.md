# Raw English Agricultural Question Dataset

**File:** `docs/research/datasets/raw_english_agricultural_questions.csv`  
**Dataset Identifier:** `KV-DATASET-EN-RAW-001`  
**Project:** KrishiVaani AI (Multilingual Agricultural RAG)  
**Total Records:** 100 (50 at creation; ENQ051-ENQ100 added for KV-150 on 2026-12-13)  
**Source-Grounded Answerable Questions:** 96 (`answerable_from_source = true`)  
**Unanswerable / Out-of-Scope Control Questions:** 4 (`answerable_from_source = false`: ENQ049, ENQ050, ENQ099, ENQ100)  
**Date of Creation:** October 2026; extended and corrected 2026-12-13  
**Hindi and Kannada sets:** see section 9 (`eval_hi.csv`, `eval_kn.csv`)  

---

## 1. Dataset Purpose

KrishiVaani AI is an 8-week research and engineering project comparing:
1. LLM-only baselines
2. Monolingual RAG (language-matched retrieval)
3. Cross-lingual RAG (queries in Hindi or Kannada retrieving English canonical ICAR documents)

This dataset provides the initial **ground-truth evaluation set** of realistic English agricultural questions. It enables reproducible benchmarking of retrieval accuracy (Recall@5, Precision@5, MRR@5), generation factual correctness, and hallucination reduction against verified Indian government agricultural documents.

---

## 2. Source Documents Used

All answerable questions are directly grounded in the official publication:
- **Title:** *ICAR Kharif Agro-Advisories for Farmers 2025*
- **Issuing Organization:** Indian Council of Agricultural Research (ICAR), Department of Agricultural Research and Education (DARE), Ministry of Agriculture and Farmers Welfare, Government of India.
- **Repository Metadata ID:** `ICAR_KHARIF_2025_EN` (defined in [`docs/agricultural_sources/metadata/documents.json`](../../agricultural_sources/metadata/documents.json))
- **Local Source Path:** `docs/agricultural_sources/raw/ICAR/English/ICAR-En-Kharif-Agro-Advisories-for-Farmers-2025.pdf`
- **Verification Status:** Verified against published digital copy (`verification_log.csv`).

---

## 3. Dataset Schema & Column Definitions

The CSV file contains exactly 13 columns in this specified order:

| Column # | Column Name | Type | Description |
| :--- | :--- | :--- | :--- |
| 1 | `question_id` | String | Unique, stable identifier (`ENQ001` to `ENQ100`). |
| 2 | `question_en` | String | Natural English agricultural question formulated as a realistic farmer/extension query. |
| 3 | `topic` | String | Categorical domain topic (1 of 10 standard agricultural categories). |
| 4 | `crop` | String | Target crop name (e.g., `Paddy`, `Maize`, `Groundnut`), or blank for general advisories. |
| 5 | `region` | String | Specific state or agro-climatic zone (e.g., `Andhra Pradesh`, `Assam`, `Himachal Pradesh`). |
| 6 | `season` | String | Agricultural season (e.g., `Kharif`). |
| 7 | `expected_answer` | String | Concise, factually verified reference answer grounded in the cited source page. |
| 8 | `source_doc_id` | String | Identifier matching `metadata/documents.json` (`ICAR_KHARIF_2025_EN`). |
| 9 | `source_title` | String | Full title of the supporting source document. |
| 10 | `source_page` | String | Exact PDF page number containing the supporting factual claim. |
| 11 | `answerable_from_source` | Boolean | `true` if sufficient factual support exists in the source; `false` otherwise. |
| 12 | `difficulty` | String | Cognitive and retrieval complexity: `easy` (factual lookup), `medium` (procedural/multi-condition), `hard` (complex dosage/multi-part). |
| 13 | `notes` | String | Extraction notes, caveats, or reasons why an unanswerable record lacks source support. |

---

## 4. How Questions and Reference Answers Were Created

1. **Direct PDF Stream Extraction & CMap Decoding:**
   - The primary PDF (`ICAR-En-Kharif-Agro-Advisories-for-Farmers-2025.pdf`, 310 pages, 17.7 MB) utilizes Type0 fonts with custom glyph identifiers.
   - Text streams and ToUnicode CMaps were programmatically parsed to reconstruct clean, human-readable text corresponding to exact page numbers.
2. **Farmer-Centric Question Formulation:**
   - Realistic questions were authored reflecting inquiries commonly encountered at Krishi Vigyan Kendras (KVKs), farmer call centers, and agricultural extension offices.
   - Questions cover critical decision points: sowing windows, seed treatment dosages, herbicide timing, pest economic threshold levels (ETL), and contingent weather planning.
3. **Strict Source Grounding:**
   - In accordance with research integrity standards, **zero fertilizer rates or pesticide dosages were invented or assumed**.
   - Chemical formulations (e.g., *Azadirachtin 1500 ppm at 3 ml/L*, *Atrazine 50% WP at 2 kg/ha*) and botanical species names faithfully reproduce the ICAR advisory.
4. **Unanswerable Control Records:**
   - Questions `ENQ049` and `ENQ050` were intentionally included as negative controls (`answerable_from_source = false`).
   - They represent realistic farmer inquiries (polyhouse strawberry subsidies in Karnataka, minimum export prices for basmati rice) that cannot be answered from the agronomic advisory, allowing future RAG pipelines to evaluate hallucination prevention and abstention behavior.

---

## 5. Topic & Difficulty Distribution

Counts below are for the 100-row file, as printed by `validate_english_dataset.py` on 2026-12-13.

### Distribution by Topic
- **Pest and disease management:** 20 questions
- **Fertilizer and nutrient management:** 19 questions
- **Sowing and planting practices:** 17 questions
- **Seed treatment and seed selection:** 14 questions
- **Crop selection and suitable growing conditions:** 6 questions
- **Weather-related agricultural advice:** 6 questions
- **Harvesting and post-harvest practices:** 6 questions
- **Weed management:** 6 questions
- **Crop-specific seasonal advisories:** 4 questions
- **Irrigation and water management:** 2 questions

### Distribution by Difficulty
- **Medium:** 51 questions
- **Easy:** 35 questions
- **Hard:** 14 questions

---

## 6. How to Load and Inspect Using Python & Pandas

```python
import pandas as pd
from pathlib import Path

# Load dataset
dataset_path = Path("docs/research/datasets/raw_english_agricultural_questions.csv")
df = pd.read_csv(dataset_path)

# Verify shape
print(f"Shape: {df.shape}")  # (100, 13)

# Filter answerable questions
answerable_df = df[df["answerable_from_source"] == True]
print(f"Answerable records: {len(answerable_df)}")

# Group by topic
print(df.groupby(["topic", "difficulty"]).size())
```

---

## 7. How to Validate the Dataset

Run the automated validation script from the repository root:

```bash
python research/scripts/validate_english_dataset.py
```

The validator verifies:
- Exactly 13 required columns in exact order
- 100% unique, non-empty `question_id` values
- Absence of duplicate or near-duplicate questions
- Valid allowed topics and difficulties
- Completeness of `expected_answer`, `source_doc_id`, `source_title`, and `source_page` for all answerable rows

---

## 8. Role in Later RAG Evaluation

In Week 2 and subsequent phases of KrishiVaani AI:
1. **Embedding Model Comparison:** This dataset will be used with candidate embedding models (`bge-m3`, `multilingual-e5-base`, `jina-embeddings-v3`) to evaluate vector retrieval metrics (Recall@5, MRR@5) in PGVector.
2. **Cross-Lingual Benchmarking:** Corresponding Hindi and Kannada translations of these questions will evaluate whether regional language farmer queries can retrieve the same canonical English ICAR chunks.
3. **Hallucination Detection:** The negative control records (`ENQ049`, `ENQ050`) will test whether the generator accurately refrains from answering out-of-corpus queries.

---

## 9. Corrections and Extension (KV-150, 2026-12-13)

**Page-level re-check of ENQ001-ENQ048.** The cited PDF pages were re-read from the visible text of each page
(pdfplumber, page box only: the PDF is made of two-page spreads, and a page's text layer also holds the facing
page). 46 of the 48 answerable rows had at least one field that did not match the page, most often the page number
(the even half of the spread was cited) and wrong doses or variety names (e.g. ENQ001: 106% -> 105% of LPA).
93 field changes were made; each one is listed with old value, new value and page in
`english_corrections_log.csv`, and the affected rows carry a note in `notes`. Question IDs did not change.

**ENQ051-ENQ100.** 48 new answerable questions from state sections not yet covered (Karnataka, Bihar,
Chhattisgarh, Haryana, Jharkhand, Madhya Pradesh, Rajasthan, Uttar Pradesh, Uttarakhand, Gujarat, Maharashtra,
Punjab, Tamil Nadu, Telangana, Odisha, Kerala), each answer taken from the cited page, plus two more unanswerable
controls (ENQ099 paddy MSP, ENQ100 PMFBY premium rate). The full visible text of the English PDF was searched:
"minimum support price", "MSP", "PMFBY" and "Fasal Bima" do not occur.

Rebuild: `python research/scripts/build_english_dataset.py` (row content is in `research/datasets_src/`).

## 10. Evaluation Datasets in Three Languages (KV-150, KV-151, KV-152 / KV-099)

| File | Rows | IDs | native_source | machine_translated_needs_review |
| :--- | ---: | :--- | ---: | ---: |
| `eval_en.csv` | 100 | ENQ001-ENQ100 | 100 | 0 |
| `eval_hi.csv` | 100 | HIQ001-HIQ100 | 40 (HIQ001-HIQ040) | 60 (HIQ041-HIQ100) |
| `eval_kn.csv` | 100 | KNQ001-KNQ100 | 41 (KNQ001-KNQ041) | 59 (KNQ042-KNQ100) |

Columns: `id, language, question, reference_answer, source_document, source_page_or_section, crop, category,
difficulty, translation_status, answerable, translated_from, parallel_en, region, notes`.
`category` is the English `topic`; `crop` uses the crop names of the backend's chunk tagger (Paddy -> Rice).

- **native_source (hi, kn):** written in Hindi or Kannada from the Hindi or Kannada pages of the ICAR
  regional-languages edition (`ICAR_KHARIF_2025_REGIONAL`, page = PDF page). Hindi: 40 questions from the Bihar,
  Chhattisgarh, Haryana, Himachal Pradesh, Jharkhand, Madhya Pradesh, Rajasthan, Uttar Pradesh and Uttarakhand
  pages. Kannada: 41 questions from the Karnataka pages 128-139 (the only Kannada pages in the edition).
  The OCR text misreads digits (e.g. Hindi "1" read as "4"), so every number was taken from the page's own text
  layer instead (Kruti Dev legacy-font layer for most Hindi pages, Unicode layer for Himachal Pradesh, Uttar
  Pradesh and the Kannada pages). One Kannada row (fipronil 0.3 G dose) follows the English edition where the
  Kannada page prints ml instead of kg; this is recorded in its `notes`.
- **machine_translated_needs_review:** Hindi or Kannada translations of answerable English questions
  (`translated_from` = ENQ id); source and page are the English original's. Numbers, units and product names are
  unchanged. These rows have **not** been reviewed by a native speaker and should be reviewed before they are
  reported as human-verified.
- **parallel_en:** for native rows, the ENQ id that asks the same thing from the English edition (blank if none);
  for translated rows, the same as `translated_from`. Used for cross-language retrieval (KV-097).
- **Shortfall:** the sources support 100 questions per language only with translations. The regional edition has
  12 usable Kannada pages, so native Kannada questions are limited to Karnataka; native Hindi questions come
  from the 9 in-scope Hindi state sections. No question was written without a cited page.
- No translated row repeats a native row's English parallel (checked by both scripts).
- The unanswerable controls are only in the English file.

Rebuild: `python research/scripts/build_eval_datasets.py`.

## 11. Validation of All Three Files

```bash
pip install -r research/requirements.txt
python research/scripts/validate_datasets.py --report docs/research/datasets/validation_report.txt
python research/scripts/validate_english_dataset.py
```

`validate_datasets.py` checks the schema, 100 rows per file, ID patterns and uniqueness, duplicate questions,
that every `source_document` is in `documents.json` with its file on disk and a valid page, the script of each
question and answer (Devanagari U+0900-097F for Hindi, Kannada U+0C80-0CFF, at least 60% of letters), the
translation-status rules, and grounding: every number in each answerable reference answer must occur in the
visible text of the cited page, and translated answers may contain only numbers from the English original.
Result on 2026-12-13: PASS, with all numbers found on the cited page for 89/89 English, 91/91 Hindi and 94/94
Kannada answerable rows that contain numbers (`validation_report.txt`). A run with deliberately broken copies
(wrong number, duplicate question, English answer in the Hindi file, unknown document) failed on all four.
The number check cannot detect a wrong word or a wrong unit; that still needs human review.
