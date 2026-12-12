"""Unit tests for KrishiVaani research evaluation scripts (KV-158, KV-160)."""

import unittest
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

from evaluate_stt_wer import character_error_rate, evaluate_records, normalize_text, word_error_rate
from analyze_hallucinations import analyze_experiments, format_markdown_table


class EvaluationMetricsTests(unittest.TestCase):
    def test_wer_exact_match_and_case_punctuation(self) -> None:
        res = word_error_rate(
            "How do I control wheat rust disease?",
            "how do i control wheat rust disease",
            language="en",
        )
        self.assertEqual(res["wer"], 0.0)
        self.assertEqual(res["substitutions"], 0)
        self.assertEqual(res["deletions"], 0)
        self.assertEqual(res["insertions"], 0)
        self.assertEqual(res["ref_words"], 7)

    def test_wer_substitution_insertion_deletion(self) -> None:
        res = word_error_rate("apply nitrogen fertilizer now", "apply potash fertilizer", language="en")
        # 1 substitution (nitrogen->potash) + 1 deletion (now) = 2 / 4 = 0.5
        self.assertEqual(res["substitutions"], 1)
        self.assertEqual(res["deletions"], 1)
        self.assertEqual(res["insertions"], 0)
        self.assertAlmostEqual(res["wer"], 0.5)

    def test_multilingual_devanagari_and_kannada_normalization(self) -> None:
        hi_norm = normalize_text("धान की फसल में पत्तियां पीली क्यों?", language="hi")
        self.assertEqual(hi_norm, "धान की फसल में पत्तियां पीली क्यों")
        hi_cer = character_error_rate("धान की फसल", "धान की फसल", language="hi")
        self.assertEqual(hi_cer["cer"], 0.0)

        kn_wer = word_error_rate("ಭತ್ತದ ಬೆಳೆಗೆ ನೀರಾವರಿ", "ಭತ್ತದ ಬೆಳೆಗೆ ನೀರಾವರಿ", language="kn")
        self.assertEqual(kn_wer["wer"], 0.0)

    def test_evaluate_records_aggregates_per_language(self) -> None:
        report = evaluate_records([
            {"sample_id": "1", "language": "en", "reference_text": "wheat rust", "hypothesis_text": "wheat rust"},
            {"sample_id": "2", "language": "hi", "reference_text": "धान रोग", "hypothesis_text": "धान कीट"},
        ])
        self.assertEqual(report["total_samples"], 2)
        self.assertEqual(report["summary_by_language"]["en"]["corpus_wer"], 0.0)
        self.assertEqual(report["summary_by_language"]["hi"]["corpus_wer"], 0.5)

    def test_analyze_experiments_with_and_without_feedback(self) -> None:
        logs = [
            {"experimentType": "A_LLM_ONLY", "language": "en", "latencyMs": 400, "retrievedDocCount": 0},
            {"experimentType": "B_RAG", "language": "en", "latencyMs": 600, "retrievedDocCount": 3},
            {"experimentType": "C_MULTILINGUAL_RAG", "language": "kn", "latencyMs": 700, "retrievedDocCount": 2},
        ]
        feedback = [
            {
                "experimentMode": "LLM_ONLY",
                "language": "en",
                "hallucinationObserved": True,
                "accuracyRating": 2,
                "relevanceRating": 3,
                "languageQualityRating": 4,
            },
            {
                "experimentMode": "RAG",
                "language": "kn",
                "hallucinationObserved": False,
                "accuracyRating": 5,
                "relevanceRating": 5,
                "languageQualityRating": 5,
            },
        ]
        summary = analyze_experiments(logs, feedback)
        self.assertEqual(summary["experiments"]["A_LLM_ONLY"]["retrieval_coverage_percent"], 0.0)
        self.assertEqual(summary["experiments"]["A_LLM_ONLY"]["hallucination_rate_percent"], 100.0)
        self.assertEqual(summary["experiments"]["B_RAG"]["retrieval_coverage_percent"], 100.0)
        self.assertEqual(summary["experiments"]["C_MULTILINGUAL_RAG"]["hallucination_rate_percent"], 0.0)

        md = format_markdown_table(summary)
        self.assertIn("A_LLM_ONLY", md)
        self.assertIn("C_MULTILINGUAL_RAG", md)


if __name__ == "__main__":
    unittest.main()
