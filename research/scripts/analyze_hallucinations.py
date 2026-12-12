"""Analyze hallucination rates, grounding coverage, and latency across Experiment A/B/C (KV-160).

Consumes real experiment log exports from GET /api/v1/experiments/logs and
optional human evaluation feedback exports from GET /api/v1/feedback.
Produces strictly observed metrics without fabricating missing annotations.
"""

from __future__ import annotations

import argparse
import json
import statistics
from pathlib import Path
from typing import Any


def _extract_items(payload: Any) -> list[dict[str, Any]]:
    if isinstance(payload, list):
        return payload
    if isinstance(payload, dict) and isinstance(payload.get("data"), list):
        return payload["data"]
    return []


def _percentile(sorted_values: list[float], pct: float) -> float | None:
    if not sorted_values:
        return None
    if len(sorted_values) == 1:
        return round(sorted_values[0], 2)
    idx = (len(sorted_values) - 1) * pct
    low = int(idx)
    high = min(low + 1, len(sorted_values) - 1)
    frac = idx - low
    return round(sorted_values[low] + (sorted_values[high] - sorted_values[low]) * frac, 2)


def analyze_experiments(
    experiment_logs: list[dict[str, Any]],
    feedback_entries: list[dict[str, Any]] | None = None,
) -> dict[str, Any]:
    """Compute latency, retrieval grounding, and hallucination metrics by experiment type & language."""
    feedback_list = feedback_entries or []
    grouped: dict[str, list[dict[str, Any]]] = {}

    for entry in experiment_logs:
        exp_type = str(entry.get("experimentType", "UNKNOWN")).strip() or "UNKNOWN"
        grouped.setdefault(exp_type, []).append(entry)

    fb_by_mode: dict[str, list[dict[str, Any]]] = {}
    for fb in feedback_list:
        mode = str(fb.get("experimentMode", "RAG")).strip() or "RAG"
        fb_by_mode.setdefault(mode, []).append(fb)

    experiment_summary: dict[str, Any] = {}
    for exp_type, rows in sorted(grouped.items()):
        latencies = sorted(float(r.get("latencyMs", 0)) for r in rows if r.get("latencyMs") is not None)
        doc_counts = [int(r.get("retrievedDocCount", 0)) for r in rows]
        grounded_count = sum(1 for c in doc_counts if c > 0)

        languages: dict[str, int] = {}
        for r in rows:
            lang = str(r.get("language", "en")).lower()
            languages[lang] = languages.get(lang, 0) + 1

        # Match feedback mode convention: A_LLM_ONLY -> LLM_ONLY, B_RAG/C_MULTILINGUAL_RAG -> RAG
        mapped_mode = "LLM_ONLY" if "LLM_ONLY" in exp_type else "RAG"
        matched_fb = fb_by_mode.get(mapped_mode, [])

        hallucinations = sum(1 for fb in matched_fb if bool(fb.get("hallucinationObserved")))
        hallucination_rate = (
            round((hallucinations * 100.0) / len(matched_fb), 2) if matched_fb else None
        )

        experiment_summary[exp_type] = {
            "total_queries": len(rows),
            "languages": languages,
            "grounded_retrieval_count": grounded_count,
            "retrieval_coverage_percent": round((grounded_count * 100.0) / len(rows), 2) if rows else 0.0,
            "mean_retrieved_docs": round(sum(doc_counts) / len(doc_counts), 2) if doc_counts else 0.0,
            "mean_latency_ms": round(statistics.mean(latencies), 2) if latencies else None,
            "median_latency_ms": round(statistics.median(latencies), 2) if latencies else None,
            "p95_latency_ms": _percentile(latencies, 0.95),
            "human_evaluated_count": len(matched_fb),
            "hallucination_observed_count": hallucinations if matched_fb else None,
            "hallucination_rate_percent": hallucination_rate,
        }

    feedback_summary_by_lang: dict[str, Any] = {}
    fb_by_lang: dict[str, list[dict[str, Any]]] = {}
    for fb in feedback_list:
        lang = str(fb.get("language", "en")).lower()
        fb_by_lang.setdefault(lang, []).append(fb)

    for lang, items in sorted(fb_by_lang.items()):
        hall_count = sum(1 for i in items if bool(i.get("hallucinationObserved")))
        feedback_summary_by_lang[lang] = {
            "evaluated": len(items),
            "hallucination_count": hall_count,
            "hallucination_rate_percent": round((hall_count * 100.0) / len(items), 2),
            "mean_accuracy": round(sum(int(i.get("accuracyRating", 0)) for i in items) / len(items), 2),
            "mean_relevance": round(sum(int(i.get("relevanceRating", 0)) for i in items) / len(items), 2),
            "mean_language_quality": round(
                sum(int(i.get("languageQualityRating", 0)) for i in items) / len(items), 2
            ),
        }

    return {
        "total_experiment_logs": len(experiment_logs),
        "total_feedback_entries": len(feedback_list),
        "experiments": experiment_summary,
        "feedback_by_language": feedback_summary_by_lang,
    }


def format_markdown_table(summary: dict[str, Any]) -> str:
    lines = [
        "| Experiment | Queries | Retrieval Coverage (%) | Mean Docs | Mean Latency (ms) | Evaluated | Hallucination Rate (%) |",
        "|---|---:|---:|---:|---:|---:|---:|",
    ]
    for exp_type, stats in summary.get("experiments", {}).items():
        hall = f"{stats['hallucination_rate_percent']}%" if stats["hallucination_rate_percent"] is not None else "Pending annotation"
        lat = f"{stats['mean_latency_ms']}" if stats["mean_latency_ms"] is not None else "N/A"
        lines.append(
            f"| {exp_type} | {stats['total_queries']} | {stats['retrieval_coverage_percent']}% | "
            f"{stats['mean_retrieved_docs']} | {lat} | {stats['human_evaluated_count']} | {hall} |"
        )
    return "\n".join(lines)


def main() -> int:
    parser = argparse.ArgumentParser(description="Analyze KrishiVaani experiment logs & hallucination rates.")
    parser.add_argument("--logs", required=True, type=Path, help="Path to JSON export from /api/v1/experiments/logs.")
    parser.add_argument("--feedback", required=False, type=Path, help="Optional JSON export from /api/v1/feedback.")
    parser.add_argument("--output", required=True, type=Path, help="Path to write JSON analysis summary.")
    args = parser.parse_args()

    logs = _extract_items(json.loads(args.logs.read_text(encoding="utf-8")))
    feedback = _extract_items(json.loads(args.feedback.read_text(encoding="utf-8"))) if args.feedback else []

    report = analyze_experiments(logs, feedback)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2, ensure_ascii=False), encoding="utf-8")
    print(format_markdown_table(report))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
