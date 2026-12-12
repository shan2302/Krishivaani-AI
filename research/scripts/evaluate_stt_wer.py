"""STT Word Error Rate (WER) and Character Error Rate (CER) evaluation for KrishiVaani AI (KV-158).

Computes exact Levenshtein word-level and character-level error rates across
English (en), Hindi (hi / Devanagari), and Kannada (kn) transcriptions.
Supports either pre-recorded hypotheses in CSV/JSON or live evaluation against
the backend POST /api/v1/voice/transcribe endpoint.
"""

from __future__ import annotations

import argparse
import csv
import json
import mimetypes
import re
import time
import unicodedata
import urllib.request
import uuid
from pathlib import Path
from typing import Any


_PUNCT_RE = re.compile(r"[^\w\s\u0900-\u097F\u0C80-\u0CFF]", re.UNICODE)


def normalize_text(text: str, language: str = "en") -> str:
    """Normalize text for fair multilingual WER/CER comparison."""
    if not text:
        return ""
    norm = unicodedata.normalize("NFC", text)
    norm = _PUNCT_RE.sub(" ", norm)
    if language.lower() == "en":
        norm = norm.lower()
    norm = re.sub(r"\s+", " ", norm).strip()
    return norm


def _levenshtein_counts(ref_seq: list[str], hyp_seq: list[str]) -> tuple[int, int, int]:
    """Return (substitutions, deletions, insertions) using minimum-edit DP."""
    n = len(ref_seq)
    m = len(hyp_seq)
    # dp[i][j] = (cost, subs, dels, ins)
    dp: list[list[tuple[int, int, int, int]]] = [
        [(0, 0, 0, 0)] * (m + 1) for _ in range(n + 1)
    ]
    for i in range(1, n + 1):
        dp[i][0] = (i, 0, i, 0)
    for j in range(1, m + 1):
        dp[0][j] = (j, 0, 0, j)

    for i in range(1, n + 1):
        for j in range(1, m + 1):
            if ref_seq[i - 1] == hyp_seq[j - 1]:
                dp[i][j] = dp[i - 1][j - 1]
            else:
                sub_c, sub_s, sub_d, sub_i = dp[i - 1][j - 1]
                del_c, del_s, del_d, del_i = dp[i - 1][j]
                ins_c, ins_s, ins_d, ins_i = dp[i][j - 1]

                candidates = [
                    (sub_c + 1, sub_s + 1, sub_d, sub_i),
                    (del_c + 1, del_s, del_d + 1, del_i),
                    (ins_c + 1, ins_s, ins_d, ins_i + 1),
                ]
                dp[i][j] = min(candidates, key=lambda item: item[0])

    _, subs, dels, ins = dp[n][m]
    return subs, dels, ins


def word_error_rate(reference: str, hypothesis: str, language: str = "en") -> dict[str, Any]:
    """Compute WER = (S + D + I) / N for a reference and hypothesis pair."""
    ref_tokens = normalize_text(reference, language).split()
    hyp_tokens = normalize_text(hypothesis, language).split()

    if not ref_tokens:
        return {
            "wer": 0.0 if not hyp_tokens else 1.0,
            "substitutions": 0,
            "deletions": 0,
            "insertions": len(hyp_tokens),
            "ref_words": 0,
        }

    subs, dels, ins = _levenshtein_counts(ref_tokens, hyp_tokens)
    wer = (subs + dels + ins) / len(ref_tokens)
    return {
        "wer": round(wer, 4),
        "substitutions": subs,
        "deletions": dels,
        "insertions": ins,
        "ref_words": len(ref_tokens),
    }


def character_error_rate(reference: str, hypothesis: str, language: str = "en") -> dict[str, Any]:
    """Compute CER = (S + D + I) / N_chars (especially informative for Indic scripts)."""
    ref_chars = list(normalize_text(reference, language).replace(" ", ""))
    hyp_chars = list(normalize_text(hypothesis, language).replace(" ", ""))

    if not ref_chars:
        return {
            "cer": 0.0 if not hyp_chars else 1.0,
            "ref_chars": 0,
        }

    subs, dels, ins = _levenshtein_counts(ref_chars, hyp_chars)
    cer = (subs + dels + ins) / len(ref_chars)
    return {
        "cer": round(cer, 4),
        "ref_chars": len(ref_chars),
    }


def transcribe_via_api(audio_path: Path, language: str, api_url: str, timeout: int = 30) -> tuple[str, float]:
    """Send an audio file to POST /api/v1/voice/transcribe and return (text, latency_ms)."""
    boundary = f"----KrishiVaaniBoundary{uuid.uuid4().hex}"
    mime_type = mimetypes.guess_type(str(audio_path))[0] or "audio/wav"
    audio_bytes = audio_path.read_bytes()

    body_parts = [
        f"--{boundary}\r\n"
        f'Content-Disposition: form-data; name="language"\r\n\r\n'
        f"{language}\r\n".encode("utf-8"),
        f"--{boundary}\r\n"
        f'Content-Disposition: form-data; name="audio"; filename="{audio_path.name}"\r\n'
        f"Content-Type: {mime_type}\r\n\r\n".encode("utf-8"),
        audio_bytes,
        f"\r\n--{boundary}--\r\n".encode("utf-8"),
    ]
    payload = b"".join(body_parts)
    req = urllib.request.Request(
        api_url,
        data=payload,
        method="POST",
        headers={"Content-Type": f"multipart/form-data; boundary={boundary}"},
    )
    start = time.perf_counter()
    with urllib.request.urlopen(req, timeout=timeout) as resp:
        data = json.loads(resp.read().decode("utf-8"))
    latency_ms = round((time.perf_counter() - start) * 1000.0, 2)
    return str(data.get("transcription", "")).strip(), latency_ms


def evaluate_records(
    records: list[dict[str, Any]],
    api_url: str | None = None,
    base_dir: Path | None = None,
) -> dict[str, Any]:
    """Evaluate a list of STT samples and aggregate per-language metrics."""
    results: list[dict[str, Any]] = []
    by_lang: dict[str, list[dict[str, Any]]] = {}

    for idx, row in enumerate(records, start=1):
        lang = str(row.get("language", "en")).strip().lower() or "en"
        reference = str(row.get("reference_text", "")).strip()
        hypothesis = str(row.get("hypothesis_text", "")).strip()
        latency_ms = row.get("latency_ms")

        if not hypothesis and api_url and row.get("audio_path"):
            audio_file = Path(row["audio_path"])
            if not audio_file.is_absolute() and base_dir is not None:
                audio_file = base_dir / audio_file
            hypothesis, latency_ms = transcribe_via_api(audio_file, lang, api_url)

        wer_stats = word_error_rate(reference, hypothesis, lang)
        cer_stats = character_error_rate(reference, hypothesis, lang)

        item = {
            "sample_id": row.get("sample_id", f"S-{idx:03d}"),
            "language": lang,
            "reference_text": reference,
            "hypothesis_text": hypothesis,
            "latency_ms": float(latency_ms) if latency_ms not in (None, "") else None,
            **wer_stats,
            **cer_stats,
        }
        results.append(item)
        by_lang.setdefault(lang, []).append(item)

    summary_by_language: dict[str, Any] = {}
    for lang, items in sorted(by_lang.items()):
        total_ref_words = sum(i["ref_words"] for i in items)
        total_edits = sum(i["substitutions"] + i["deletions"] + i["insertions"] for i in items)
        corpus_wer = round(total_edits / total_ref_words, 4) if total_ref_words > 0 else 0.0
        avg_cer = round(sum(i["cer"] for i in items) / len(items), 4)
        latencies = [i["latency_ms"] for i in items if i["latency_ms"] is not None]
        summary_by_language[lang] = {
            "samples": len(items),
            "corpus_wer": corpus_wer,
            "corpus_wer_percent": round(corpus_wer * 100.0, 2),
            "mean_cer": avg_cer,
            "mean_cer_percent": round(avg_cer * 100.0, 2),
            "mean_latency_ms": round(sum(latencies) / len(latencies), 2) if latencies else None,
        }

    return {
        "total_samples": len(results),
        "summary_by_language": summary_by_language,
        "samples": results,
    }


def load_manifest(path: Path) -> list[dict[str, Any]]:
    if path.suffix.lower() == ".json":
        data = json.loads(path.read_text(encoding="utf-8"))
        return data if isinstance(data, list) else data.get("samples", [])
    with path.open("r", encoding="utf-8", newline="") as f:
        return list(csv.DictReader(f))


def main() -> int:
    parser = argparse.ArgumentParser(description="Measure KrishiVaani STT Word Error Rate (WER) & CER.")
    parser.add_argument("--input", required=True, type=Path, help="Path to CSV or JSON STT evaluation manifest.")
    parser.add_argument("--output", required=True, type=Path, help="Path to write JSON evaluation summary.")
    parser.add_argument("--api-url", default=None, help="Optional live /api/v1/voice/transcribe URL.")
    args = parser.parse_args()

    records = load_manifest(args.input)
    report = evaluate_records(records, api_url=args.api_url, base_dir=args.input.parent)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2, ensure_ascii=False), encoding="utf-8")
    print(json.dumps(report["summary_by_language"], indent=2, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
