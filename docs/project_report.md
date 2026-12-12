# KrishiVaani-AI: Multilingual Voice-Enabled Agricultural Question Answering Using Retrieval-Augmented Generation

**Academic Project Report (Draft — Verified Implementation & Methodology)**

---

## Title Page

- **Project Title:** KrishiVaani-AI: Multilingual Voice-Enabled Agricultural Question Answering Using Retrieval-Augmented Generation
- **Team Members:**
  - Shantanu Rathore Singh
  - Vedh Nayak K
  - S A Dheeraj
  - Nithish Murthy
- **Department:** Information Science and Engineering (ISE)
- **Institution:** RV Institute of Technology and Management (RVITM)
- **Guide:** Dr. Surbhi Agrawal (HoD & Professor)
- **Academic Year:** 2026–27

---

## Table of Contents

1. [Abstract](#1-abstract)
2. [Introduction](#2-introduction)
3. [Literature Review](#3-literature-review)
4. [Proposed System](#4-proposed-system)
5. [System Implementation](#5-system-implementation)
6. [Experimental Methodology & Evaluation Metrics](#6-experimental-methodology--evaluation-metrics)
7. [Results & Discussion](#7-results--discussion)
8. [Limitations & Scope](#8-limitations--scope)
9. [Conclusion & Future Work](#9-conclusion--future-work)
10. [References](#10-references)
11. [Appendix: System Screens & Verification](#11-appendix-system-screens--verification)

---

## 1. Abstract

Indian farmers frequently face barriers when accessing reliable, actionable agricultural guidance due to linguistic diversity, technical terminology, and scattered advisory documents. While Large Language Models (LLMs) offer conversational accessibility, ungrounded LLM responses can suffer from hallucinations—producing plausible-sounding yet inaccurate recommendations regarding fertilizers, pesticides, irrigation, or disease management.

**KrishiVaani-AI** addresses this challenge by combining multilingual **Retrieval-Augmented Generation (RAG)** with **Speech-to-Text (Whisper)** and **open-source Text-to-Speech (TTS)** across **English (`en`)**, **Hindi (`hi`)**, and **Kannada (`kn`)**. The system integrates a Spring Boot 4 + Spring AI backend, PostgreSQL with PGVector (`1536`-dimensional HNSW cosine index), curated agricultural advisories (e.g., ICAR and TNAU sources), and a responsive React 19 frontend. In addition to conversational Q&A with inline source citations, the platform provides built-in experiment endpoints (Experiment A: LLM-only baseline, Experiment B: English RAG, Experiment C: Multilingual RAG), human evaluation feedback persistence, and Python evaluation scripts for Word Error Rate (WER) and hallucination analysis.

*(Note: Final quantitative Experiment A/B/C comparison figures will be populated here once live dataset evaluation runs KV-155 through KV-157 are completed.)*

---

## 2. Introduction

### 2.1 Background & Problem Statement
Agricultural extension advisories published by institutions such as ICAR and state agricultural universities contain verified crop-management recommendations, yet many farmers cannot easily search long English PDF documents or verify whether an AI assistant's answer is factually grounded. KrishiVaani-AI bridges this gap through grounded, citation-backed multilingual question answering via both text and voice.

### 2.2 Research Questions & Objectives
Following `docs/Research_Question_Objectives_scope.md`:
- **Primary Research Question:** *Can a multilingual Retrieval-Augmented Generation (RAG) system provide more accurate, relevant, and grounded agricultural answers with fewer hallucinations than a standard LLM for users asking questions in English, Hindi, and Kannada?*
- **Core Technical Objectives:**
  1. Build an end-to-end multilingual RAG backend using Spring Boot, Spring AI, and PostgreSQL/PGVector.
  2. Support text and voice interaction across English, Hindi (Devanagari), and Kannada.
  3. Attach verifiable source citations (`SourceCitationDTO`) to retrieved agricultural responses.
  4. Compare LLM-only vs. RAG vs. Cross-Lingual RAG using quantitative metrics (Precision, Recall, WER, Hallucination Rate, and latency).

---

## 3. Literature Review

A full review of 11 foundational works is documented in [KV-002-multilingual-rag-agricultural-ai.md](KV-002-multilingual-rag-agricultural-ai.md) and [literature_log.md](literature_log.md):
- **RAG Foundations:** Lewis et al. (2020) demonstrated that combining parametric generation with dense non-parametric retrieval improves factuality on knowledge-intensive tasks.
- **Multilingual RAG Challenges:** Chirkova et al. (2024) highlighted cross-lingual retrieval gaps, prompt-language drift, and named-entity variation across 13 languages, motivating KrishiVaani's explicit language-detection and script-enforced prompting (`LanguageDetectionService`, `RagService`).
- **Indic NLP & Retrieval:** IndicBART (Dabre et al., 2022), IndicBERT/IndicXTREME (Doddapaneni et al., 2023), IndicTrans2 (Gala et al., 2023), and IndicIRSuite (Haq et al., 2024) establish the importance of evaluating Hindi and Kannada retrieval rather than assuming parity with English.
- **Agricultural QA & Speech:** Krishi Sathi (2025) informs intent-aware agricultural QA, while Whisper (Radford et al., 2022) and open-source TTS engines (Piper, eSpeak-NG, AI4Bharat Indic-TTS) support voice accessibility.

---

## 4. Proposed System

The end-to-end architecture (illustrated in `docs/architecture/krishivaani-architecture.svg` and `docs/TECHNICAL_ARCHITECTURE.md`) processes queries through:
1. **Input Layer:** Text or microphone audio recorded in the React UI (`Chat.jsx`), plus direct file/text ingestion for administrators.
2. **Voice Layer (`VoiceController` & `SpeechService`):** Whisper (`whisper-large-v3-turbo`) transcribes spoken audio into English, Hindi, or Kannada text; open-source TTS (`piper`, `espeak-ng`, OpenAI-compatible TTS server, or local Windows SAPI) synthesizes spoken responses (`POST /api/v1/voice/tts` and `POST /api/v1/voice/query`).
3. **Retrieval & Grounding Layer (`RagService`, `KnowledgeServiceImpl`, `DocumentIngestionPipeline`):** Queries are embedded (`gemini-embedding-2-preview`, 1536 dimensions) and searched against `public.agricultural_vectors` in PGVector using language-filtered cosine similarity with cross-lingual fallback (`topK = 4`, `threshold = 0.3`).
4. **Generation & Citation Layer:** Retrieved chunks are formatted into a strict grounding prompt instructing the LLM (`qwen3:8b` via Ollama or `openai/gpt-oss-120b` via Groq OpenAI-compatible API) to respond in the target language using farmer-friendly bullet points, accompanied by structured `SourceCitationDTO` cards (`SourceList.jsx`, `SourceCard.jsx`).

---

## 5. System Implementation

### 5.1 Backend (`backend/`)
- **Framework:** Java 21, Spring Boot 4.1.1, Spring AI 2.0.1, Spring Data JPA, Spring Security (stateless JWT + `ROLE_USER` / `ROLE_ADMIN`).
- **Persistence:** PostgreSQL 16 + PGVector storing `users`, `questions`, `chat_history`, `agricultural_documents`, `experiment_logs`, `evaluation_feedback`, and `agricultural_vectors`.
- **REST APIs:** Documented in [API_DOCUMENTATION.md](API_DOCUMENTATION.md) covering `/api/auth/**`, `/api/v1/chat/**`, `/api/v1/questions/**`, `/api/v1/documents/**`, `/api/v1/knowledge/**`, `/api/v1/voice/**`, `/api/v1/feedback/**`, and `/api/v1/experiments/**`.

### 5.2 Frontend (`frontend/`)
- **Stack:** React 19, Vite 8, Bootstrap 5, `@assistant-ui/react`, Axios, React Router v7, `lucide-react`.
- **Multilingual & Accessibility Features:** Noto Sans Devanagari and Noto Sans Kannada typography, `dir="auto"` message bubbles, language selector (`Auto Detect`, `en`, `hi`, `kn`), collapsible history sidebar, responsive mobile drawer, inline source cards, audio playback (`Listen` / `Stop` with Web Speech API fallback), and an interactive evaluation modal (`FeedbackModal.jsx`).

### 5.3 Research & QA Tooling (`research/` & `postman/`)
- **Dataset Validation:** `research/scripts/validate_english_dataset.py`.
- **Speech Evaluation (`KV-158`):** `research/scripts/evaluate_stt_wer.py` computing exact Levenshtein Word Error Rate (WER) and Character Error Rate (CER) for English, Hindi, and Kannada.
- **Hallucination & Latency Analysis (`KV-160`):** `research/scripts/analyze_hallucinations.py` aggregating `/api/v1/experiments/logs` and `/api/v1/feedback` exports.
- **API Regression Suite:** `postman/KrishiVaani AI.postman_collection.json` (40 requests across 8 folders with automated `pm.test` assertions).

---

## 6. Experimental Methodology & Evaluation Metrics

- **Experiment A (LLM-Only Baseline):** `POST /api/v1/experiments/llm-only` (`A_LLM_ONLY`) sends queries directly to the LLM without vector retrieval.
- **Experiment B (English RAG):** `POST /api/v1/experiments/rag` (`B_RAG`) retrieves top-K passages from PGVector and conditions generation on retrieved context.
- **Experiment C (Multilingual RAG):** `POST /api/v1/experiments/multilingual-rag` (`C_MULTILINGUAL_RAG`) executes language-detected retrieval with cross-lingual fallback across English, Hindi, and Kannada.
- **Metrics Defined:**
  - **Retrieval Precision & Recall** against curated QA datasets.
  - **Word Error Rate (WER)** = `(Substitutions + Deletions + Insertions) / Reference Words` and **CER** for Indic scripts.
  - **Hallucination Rate (%)** = percentage of evaluated responses marked as containing unsupported or fabricated claims via `EvaluationFeedback`.
  - **End-to-End Latency (ms)** recorded per experiment run in `experiment_logs`.

---

## 7. Results & Discussion

### 7.1 Software Verification Results (Observed)
- **Backend Automated Tests (`./mvnw test`):** 101/101 JUnit 5 & Spring Boot MockMvc tests passing (unit tests for `RagService`, `SpeechService`, `KnowledgeService`, `LanguageDetectionService`, `JwtService`, `AuthService`, `ChatHistoryService`, `ExperimentLoggingService`, and controller/integration tests for Auth/JWT/RBAC, Chat, Knowledge, Voice STT/TTS/Pipeline, Feedback, and Experiments).
- **Frontend Automated Tests (`npm test` & `npm run build`):** 12/12 Vitest + React Testing Library tests passing (`SourceCard`, `AuthFlows`, `Chat`, `FeedbackModal`), 0 ESLint errors, and clean Vite production bundle.
- **Python Evaluation Suite (`test_evaluation_metrics.py`):** 5/5 `unittest` checks passing for multilingual WER/CER normalization and experiment/hallucination aggregation.

### 7.2 Experimental Evaluation Results (Experiment A vs. B vs. C & STT WER)
- **Status:** `[Pending execution of live Experiment A/B/C dataset runs (KV-155, KV-156, KV-157) and audio WER benchmark collection]`
- No synthetic or fabricated metrics are reported here. Once live runs are executed against PostgreSQL/PGVector and the Groq/Ollama runtime, results should be exported from `GET /api/v1/experiments/logs` and `GET /api/v1/feedback` and processed via `research/scripts/analyze_hallucinations.py` and `research/scripts/evaluate_stt_wer.py`.

---

## 8. Limitations & Scope

- **Language Scope:** Initial support is scoped to **English**, **Hindi**, and **Kannada**; other regional Indian languages and rural dialects are out of scope for the current release.
- **Domain Boundaries:** Does not replace certified agronomists, perform image-based plant pathology diagnosis, integrate IoT/satellite sensors, or provide financial/marketplace/yield-prediction services.
- **Runtime Dependencies:** Live RAG retrieval and Whisper transcription require configured environment credentials (`DB_URL`, `JWT_SECRET`, `GROQ_API_KEY`, `GEMINI_API_KEY`) or local Ollama/PGVector services; offline backend TTS relies on `piper` or `espeak-ng` (installed automatically in `backend/Dockerfile`) or browser Web Speech API fallback.

---

## 9. Conclusion & Future Work

KrishiVaani-AI demonstrates a complete, modular architecture for grounded multilingual agricultural question answering combining Spring Boot, Spring AI, PGVector, React, Whisper STT, and open-source TTS. Automated verification confirms that authentication, role-based access control, document ingestion, RAG citation formatting, multilingual rendering, voice STT/TTS endpoints, human feedback collection, and quantitative Python evaluation tools function reliably as designed.

**Future Work:**
1. Execute full-scale Experiment A, B, and C benchmarks across 100+ English, Hindi, and Kannada agricultural questions (`KV-150`–`KV-157`) and analyze measured hallucination reductions (`KV-160`).
2. Benchmark Piper ONNX voices and AI4Bharat Indic-TTS models on recorded farmer speech in noisy outdoor conditions (`KV-158`).
3. Expand verified ICAR/state-university regional advisory corpora across additional crops and seasons.

---

## 10. References

1. Lewis, P., Perez, E., Piktus, A., Petroni, F., Karpukhin, V., Goyal, N., et al. (2020). *Retrieval-Augmented Generation for Knowledge-Intensive NLP Tasks*. NeurIPS 2020.
2. Chirkova, N., Rau, D., Déjean, H., Formal, T., Clinchant, S., & Nikoulina, V. (2024). *Retrieval-Augmented Generation in Multilingual Settings*.
3. Dabre, R., Shrotriya, H., Kunchukuttan, A., Puduppully, R., Khapra, M. M., & Kumar, P. (2022). *IndicBART: A Pre-trained Model for Indic Natural Language Generation*. Findings of ACL 2022.
4. Doddapaneni, S., Aralikatte, R., Ramesh, G., Goyal, S., Khapra, M. M., Kunchukuttan, A., & Kumar, P. (2023). *Towards Leaving No Indic Language Behind: Building Monolingual Corpora, Benchmark and Models for Indic Languages* (IndicBERT v2 / IndicXTREME). ACL 2023.
5. Gala, J., Chitale, P. A., AK, R., Gumma, V., Doddapaneni, S., Kumar, A., et al. (2023). *IndicTrans2: Towards High-Quality and Accessible Machine Translation Models for all 22 Scheduled Indian Languages*. TMLR 2023.
6. Haq, S., et al. (2024). *IndicIRSuite: Multilingual Information Retrieval Benchmarks for Indian Languages*.
7. Shi, P., Bai, H., & Lin, J. (2021). *Cross-Lingual Training of Dense Retrievers for Document Retrieval*.
8. Radford, A., Kim, J. W., Xu, T., Brockman, G., McLeavey, C., & Sutskever, I. (2022). *Robust Speech Recognition via Large-Scale Weak Supervision (Whisper)*. OpenAI.
9. AI4Bharat. *Indic-TTS: Open-Source Text-to-Speech Models for Indian Languages*. https://github.com/AI4Bharat/Indic-TTS
10. Open Home Foundation. *Piper TTS: Fast, Local Neural Text-to-Speech*. https://github.com/OHF-Voice/piper1-gpl
11. Indian Council of Agricultural Research (ICAR). *ICAR Kharif Agro-Advisories for Farmers 2025*. https://icar.gov.in/

---

## 11. Appendix: System Screens & Verification

All frontend screens (`LoginPage`, `RegisterPage`, `Chat`, `SourceList`/`SourceCard`, `FeedbackModal`) are verified via ESLint, Vitest + React Testing Library (`12/12` passing), and Vite production build (`frontend/dist/`). Live browser screenshot capture for the appendix is pending Chrome DevTools connection / live `.env` backend startup (`KV-183`).
