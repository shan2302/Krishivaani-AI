#!/usr/bin/env python3
"""KV-071: Top-K retrieval sweep against the running backend's knowledge search API.

For every answerable question in a dataset CSV, it calls

    GET /api/v1/knowledge/search?query=...&topK=K&threshold=T[&language=..]

for each K in --ks (default 3 5 8 10) and scores the returned citations against the
question's source location. A citation is *relevant* when its title is the ingested title
of the question's source document and its page is within --page-tolerance of the
question's source page.

Metrics per K (averaged over questions):
  hit_rate@K     share of questions with at least one relevant citation in the top K
  precision@K    relevant citations / K   (one source page per question, so this is
                 bounded by how many chunks that page produced; read it with hit_rate)
  mrr@K          mean reciprocal rank of the first relevant citation (0 if none)
  returned@K     mean number of citations returned (can be < K because of the threshold)

Raw API responses are cached in research/results/raw/topk_sweep.jsonl (one line per
question x K x threshold x language filter), so a rerun only calls the API for what is
missing. If the backend cannot be reached nothing is invented: the table and note say
NOT COMPUTED with the reason.

Usage (from the repository root, backend running with the sources ingested):

    python research/scripts/topk_sweep.py
    python research/scripts/topk_sweep.py --dataset <csv> --language-filter hi --ks 3 5 8 10
"""
from __future__ import annotations

import argparse
import csv
import datetime as dt
import json
import statistics
import sys
import time
from pathlib import Path
from urllib import error, parse, request

ROOT = Path(__file__).resolve().parents[2]
DEFAULT_DATASET = ROOT / "docs/research/datasets/raw_english_agricultural_questions.csv"
RAW = ROOT / "research/results/raw/topk_sweep.jsonl"
TABLE = ROOT / "research/results/tables/kv071_topk_sweep.csv"
PER_QUESTION = ROOT / "research/results/tables/kv071_topk_sweep_per_question.csv"
NOTE = ROOT / "research/results/kv071_topk_sweep_note.md"

sys.path.insert(0, str(Path(__file__).resolve().parent))
from ingest_sources import MANIFEST  # noqa: E402  (titles used at ingestion time)

# source_doc_id in the datasets -> title the document was ingested under (per language).
DOC_TITLES = {
    "ICAR_KHARIF_2025_EN": {MANIFEST[0]["title"]},
    "ICAR_KHARIF_2025_REGIONAL": {MANIFEST[1]["title"], MANIFEST[2]["title"]},
    "ICAR_KHARIF_2025_REGIONAL_HI": {MANIFEST[1]["title"]},
    "ICAR_KHARIF_2025_REGIONAL_KN": {MANIFEST[2]["title"]},
}


def col(row: dict, *names: str) -> str:
    for n in names:
        if n in row and row[n] is not None:
            return row[n].strip()
    return ""


def load_questions(path: Path) -> list[dict]:
    out = []
    with path.open(encoding="utf-8") as fh:
        for row in csv.DictReader(fh):
            answerable = col(row, "answerable_from_source").lower()
            if answerable in ("false", "no", "0"):
                continue  # unanswerable controls have no source page to retrieve
            page_raw = col(row, "source_page", "source_page_or_section")
            try:
                page = int(page_raw.split("-")[0].split(";")[0].strip().lstrip("p.").strip())
            except ValueError:
                page = None
            out.append({
                "id": col(row, "question_id", "id"),
                "question": col(row, "question_en", "question"),
                "doc": col(row, "source_doc_id", "source_document"),
                "page": page,
            })
    return out


def cache_key(qid: str, k: int, threshold: float, lang: str | None) -> str:
    return f"{qid}|{k}|{threshold}|{lang or ''}"


def load_cache() -> dict[str, dict]:
    cache: dict[str, dict] = {}
    if RAW.exists():
        for line in RAW.read_text(encoding="utf-8").splitlines():
            if line.strip():
                rec = json.loads(line)
                cache[rec["key"]] = rec
    return cache


def search(base: str, query: str, k: int, threshold: float, lang: str | None, retries: int) -> dict:
    params = {"query": query, "topK": k, "threshold": threshold}
    if lang:
        params["language"] = lang
    url = f"{base}/api/v1/knowledge/search?{parse.urlencode(params)}"
    delay = 2.0
    for attempt in range(1, retries + 1):
        try:
            with request.urlopen(url, timeout=120) as resp:
                return json.loads(resp.read().decode("utf-8"))
        except error.HTTPError as exc:
            if exc.code in (429, 500, 502, 503, 504) and attempt < retries:
                time.sleep(delay)
                delay *= 2
                continue
            raise
        except error.URLError:
            if attempt < retries:
                time.sleep(delay)
                delay *= 2
                continue
            raise
    raise RuntimeError("unreachable")


def score(citations: list[dict], q: dict, k: int, tolerance: int) -> dict:
    titles = DOC_TITLES.get(q["doc"], set())
    rel = []
    for c in citations[:k]:
        page = c.get("page")
        ok = c.get("title") in titles and q["page"] is not None and page is not None and abs(page - q["page"]) <= tolerance
        rel.append(ok)
    first = next((i + 1 for i, r in enumerate(rel) if r), None)
    return {"hit": int(any(rel)), "precision": sum(rel) / k, "rr": (1 / first) if first else 0.0, "returned": len(rel)}


def write_not_computed(reason: str, args) -> None:
    TABLE.parent.mkdir(parents=True, exist_ok=True)
    with TABLE.open("w", newline="", encoding="utf-8") as fh:
        w = csv.writer(fh, lineterminator="\n")
        w.writerow(["k", "threshold", "language_filter", "questions", "hit_rate", "precision", "mrr", "mean_returned"])
        for k in args.ks:
            w.writerow([k, args.threshold, args.language_filter or "", f"NOT COMPUTED: {reason}", "", "", "", ""])
    NOTE.write_text(
        "# KV-071 Top-K sweep\n\n"
        f"NOT COMPUTED: {reason}\n\n"
        "Run `python research/scripts/topk_sweep.py` with the backend running and the sources ingested "
        "(`research/scripts/ingest_sources.py`).\n", encoding="utf-8")
    print(f"NOT COMPUTED: {reason}", file=sys.stderr)


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--base-url", default="http://localhost:8080")
    ap.add_argument("--dataset", type=Path, default=DEFAULT_DATASET)
    ap.add_argument("--ks", type=int, nargs="+", default=[3, 5, 8, 10])
    ap.add_argument("--threshold", type=float, default=0.3, help="similarity threshold (backend default 0.3)")
    ap.add_argument("--language-filter", choices=["en", "hi", "kn"], default=None)
    ap.add_argument("--page-tolerance", type=int, default=0)
    ap.add_argument("--retries", type=int, default=5)
    ap.add_argument("--sleep", type=float, default=0.0, help="pause between API calls (rate limits)")
    args = ap.parse_args()
    base = args.base_url.rstrip("/")

    questions = load_questions(args.dataset)
    unknown = sorted({q["doc"] for q in questions if q["doc"] not in DOC_TITLES})
    if unknown:
        print(f"warning: no ingested title known for {unknown}; their citations can never count as relevant",
              file=sys.stderr)
    try:
        with request.urlopen(f"{base}/api/v1/health", timeout=10):
            pass
    except Exception as exc:  # noqa: BLE001
        write_not_computed(f"backend not reachable at {base} ({exc})", args)
        return 2

    cache = load_cache()
    RAW.parent.mkdir(parents=True, exist_ok=True)
    failures = 0
    with RAW.open("a", encoding="utf-8") as raw_fh:
        for q in questions:
            for k in args.ks:
                key = cache_key(q["id"], k, args.threshold, args.language_filter)
                if key in cache:
                    continue
                try:
                    resp = search(base, q["question"], k, args.threshold, args.language_filter, args.retries)
                except Exception as exc:  # noqa: BLE001
                    failures += 1
                    print(f"{q['id']} K={k}: {exc}", file=sys.stderr)
                    continue
                rec = {"key": key, "question_id": q["id"], "k": k, "threshold": args.threshold,
                       "language_filter": args.language_filter,
                       "fetched_at": dt.datetime.now(dt.timezone.utc).isoformat(timespec="seconds"),
                       "citations": (resp.get("data") or {}).get("citations", [])}
                raw_fh.write(json.dumps(rec, ensure_ascii=False) + "\n")
                cache[key] = rec
                if args.sleep:
                    time.sleep(args.sleep)

    per_q, summary = [], []
    for k in args.ks:
        scores = []
        for q in questions:
            rec = cache.get(cache_key(q["id"], k, args.threshold, args.language_filter))
            if rec is None:
                continue
            s = score(rec["citations"], q, k, args.page_tolerance)
            scores.append(s)
            per_q.append({"question_id": q["id"], "k": k, "source_doc": q["doc"], "source_page": q["page"],
                          "retrieved_pages": ";".join(str(c.get("page")) for c in rec["citations"][:k]),
                          **{n: round(v, 4) for n, v in s.items()}})
        if not scores:
            summary.append([k, args.threshold, args.language_filter or "", "NOT COMPUTED: no responses", "", "", "", ""])
            continue
        summary.append([k, args.threshold, args.language_filter or "", len(scores),
                        round(statistics.mean(s["hit"] for s in scores), 4),
                        round(statistics.mean(s["precision"] for s in scores), 4),
                        round(statistics.mean(s["rr"] for s in scores), 4),
                        round(statistics.mean(s["returned"] for s in scores), 2)])

    TABLE.parent.mkdir(parents=True, exist_ok=True)
    with TABLE.open("w", newline="", encoding="utf-8") as fh:
        w = csv.writer(fh, lineterminator="\n")
        w.writerow(["k", "threshold", "language_filter", "questions", "hit_rate", "precision", "mrr", "mean_returned"])
        w.writerows(summary)
    with PER_QUESTION.open("w", newline="", encoding="utf-8") as fh:
        if per_q:
            w = csv.DictWriter(fh, fieldnames=list(per_q[0].keys()), lineterminator="\n")
            w.writeheader()
            w.writerows(per_q)

    lines = ["# KV-071 Top-K sweep", "",
             f"Generated by `research/scripts/topk_sweep.py` on "
             f"{dt.datetime.now(dt.timezone.utc).strftime('%Y-%m-%d %H:%M UTC')} against `{base}`.", "",
             f"- Dataset: `{args.dataset.relative_to(ROOT)}` ({len(questions)} answerable questions)",
             f"- Similarity threshold: {args.threshold}; language filter: {args.language_filter or 'none'}; "
             f"page tolerance: {args.page_tolerance}",
             f"- API calls that failed after retries: {failures}", "",
             "| K | questions | hit rate | precision@K | MRR | mean citations returned |",
             "|---|---|---|---|---|---|"]
    lines += [f"| {r[0]} | {r[3]} | {r[4]} | {r[5]} | {r[6]} | {r[7]} |" for r in summary]
    lines += ["", "Relevant = citation from the question's source document on the question's source page. "
                  "Each question has one source page, so precision@K is capped by the chunks that page produced; "
                  "compare K values on hit rate and MRR. The choice of K for the app is left to the team "
                  "after reading these numbers."]
    NOTE.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print("\n".join(lines))
    return 0 if failures == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
