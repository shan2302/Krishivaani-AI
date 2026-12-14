"""Evaluate Hindi and Kannada response language quality for KrishiVaani AI (KV-106, KV-159).

Computes objective linguistic & script adherence metrics across English (en), Hindi (hi),
and Kannada (kn) responses stored in JSONL/JSON/CSV files or exported evaluation logs:
  - Target script purity ratio (Devanagari U+0900-U+097F for hi; Kannada U+0C80-U+0CFF for kn; Latin for en)
  - Non-empty & minimum-length completion check
  - Formatting compliance (markdown table pipe absence, structured bullets/steps)
  - Optional human language-quality ratings (1-5) aggregation when present
"""

from __future__ import annotations

import argparse
import csv
import json
from pathlib import Path
from typing import Any


def count_script_chars(text: str) -> dict[str, int]:
    """Count alphabetic characters by script (Devanagari, Kannada, Latin)."""
    devanagari = 0
    kannada = 0
    latin = 0
    for ch in text or "":
        code = ord(ch)
        if 0x0900 <= code <= 0x097F:
            devanagari += 1
        elif 0x0C80 <= code <= 0x0CFF:
            kannada += 1
        elif ("a" <= ch <= "z") or ("A" <= ch <= "Z"):
            latin += 1
    return {
        "devanagari": devanagari,
        "kannada": kannada,
        "latin": latin,
        "total_alpha": devanagari + kannada + latin,
    }


def score_response_language_quality(answer: str, language: str) -> dict[str, Any]:
    """Compute script purity and formatting adherence for a single model answer."""
    lang = (language or "en").strip().lower()
    text = (answer or "").strip()
    counts = count_script_chars(text)
    total = counts["total_alpha"]

    if total == 0:
        purity = 0.0
    elif lang == "hi":
        purity = round(counts["devanagari"] / total, 4)
    elif lang == "kn":
        purity = round(counts["kannada"] / total, 4)
    else:
        purity = round(counts["latin"] / total, 4)

    has_table_pipes = any(line.strip().startswith("|") and line.strip().endswith("|") for line in text.splitlines())
    is_non_empty = len(text) >= 15
    script_compliant = purity >= (0.65 if lang in ("hi", "kn") else 0.85)

    return {
        "language": lang,
        "char_length": len(text),
        "target_script_purity": purity,
        "script_compliant": script_compliant,
        "no_markdown_table": not has_table_pipes,
        "non_empty": is_non_empty,
        **counts,
    }


def evaluate_language_records(records: list[dict[str, Any]]) -> dict[str, Any]:
    """Aggregate per-language script purity, compliance rates, and optional human ratings."""
    by_lang: dict[str, list[dict[str, Any]]] = {}
    for rec in records:
        lang = str(rec.get("language", "en")).strip().lower() or "en"
        resp_obj = rec.get("response") if isinstance(rec.get("response"), dict) else {}
        answer = rec.get("answer") if rec.get("answer") is not None else resp_obj.get("answer", "")
        scored = score_response_language_quality(str(answer or ""), lang)
        if rec.get("languageQualityRating") is not None:
            scored["human_rating"] = float(rec["languageQualityRating"])
        by_lang.setdefault(lang, []).append(scored)

    summary: dict[str, Any] = {}
    for lang, items in sorted(by_lang.items()):
        n = len(items)
        purities = [i["target_script_purity"] for i in items]
        compliant = sum(1 for i in items if i["script_compliant"])
        non_empty = sum(1 for i in items if i["non_empty"])
        human = [i["human_rating"] for i in items if "human_rating" in i]
        summary[lang] = {
            "samples": n,
            "mean_target_script_purity": round(sum(purities) / n, 4) if n else 0.0,
            "script_compliance_rate_percent": round(100.0 * compliant / n, 2) if n else 0.0,
            "non_empty_rate_percent": round(100.0 * non_empty / n, 2) if n else 0.0,
            "mean_human_language_quality_1to5": round(sum(human) / len(human), 2) if human else None,
        }

    return {"total_samples": sum(len(v) for v in by_lang.values()), "summary_by_language": summary}


def load_records(paths: list[Path]) -> list[dict[str, Any]]:
    records: list[dict[str, Any]] = []
    for p in paths:
        if not p.exists():
            continue
        if p.suffix.lower() == ".jsonl":
            for line in p.read_text(encoding="utf-8").splitlines():
                if line.strip():
                    rec = json.loads(line)
                    if rec.get("status", "ok") == "ok":
                        records.append(rec)
        elif p.suffix.lower() == ".json":
            data = json.loads(p.read_text(encoding="utf-8"))
            if isinstance(data, dict) and isinstance(data.get("data"), list):
                records.extend(data["data"])
            elif isinstance(data, list):
                records.extend(data)
        elif p.suffix.lower() == ".csv":
            with p.open("r", encoding="utf-8", newline="") as f:
                records.extend(csv.DictReader(f))
    return records


def main() -> int:
    ap = argparse.ArgumentParser(description="Evaluate multilingual answer language quality (KV-106 / KV-159).")
    ap.add_argument("--inputs", nargs="+", type=Path, required=True, help="JSONL/JSON/CSV files with model answers.")
    ap.add_argument("--output", type=Path, required=True, help="Output JSON report path.")
    args = ap.parse_args()

    records = load_records(args.inputs)
    report = evaluate_language_records(records)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2, ensure_ascii=False), encoding="utf-8")
    print(json.dumps(report, indent=2, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
