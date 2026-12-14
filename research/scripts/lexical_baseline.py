"""Offline lexical page-retrieval baseline for KV-153 / KV-097 (no API keys, no backend).

This is NOT the KrishiVaani system. It ranks whole PDF pages with BM25 over the same text the
knowledge base is built from, using the same questions and gold pages as
research/scripts/run_experiments.py (crosslang_jobs). It gives a reference point that needs no
embeddings: what plain keyword matching achieves, per language and across languages.

Corpora (one "document" per page):
  en  visible-area text of every page of the English ICAR PDF (pdfplumber, as in validate_datasets.py)
  hi  pages of docs/agricultural_sources/processed/ICAR_KHARIF_2025_REGIONAL_HI.txt ([[page:N]] markers)
  kn  pages of docs/agricultural_sources/processed/ICAR_KHARIF_2025_REGIONAL_KN.txt

Outputs:
  research/results/tables/lexical_baseline_page_retrieval.csv
  research/results/tables/lexical_baseline_per_query.csv

    python research/scripts/lexical_baseline.py
"""
from __future__ import annotations

import csv
import json
import math
import re
import sys
import unicodedata
from collections import Counter
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from run_experiments import CROSS_CUTS, ROOT, SRC, TABLES, crosslang_jobs, load_rows  # noqa: E402
from validate_datasets import Pages  # noqa: E402

K1, B = 1.5, 0.75
DIRECTIONS = ["en>en", "hi>hi", "kn>kn", "hi>en", "kn>en", "en>hi", "en>kn"]


def tokens(text: str) -> list[str]:
    kept = "".join(c if unicodedata.category(c)[0] in "LMN" else " " for c in text.lower())
    return kept.split()


def corpus(lang: str) -> dict[int, list[str]]:
    if lang == "en":
        docs = {d["document_id"]: d for d in
                json.load(open(SRC / "metadata" / "documents.json", encoding="utf-8"))["documents"]}
        pages = Pages(docs)
        import pdfplumber
        with pdfplumber.open(SRC / docs["ICAR_KHARIF_2025_EN"]["file"]) as pdf:
            n = len(pdf.pages)
        return {p: tokens(pages.text("ICAR_KHARIF_2025_EN", p)) for p in range(1, n + 1)}
    text = (SRC / "processed" / f"ICAR_KHARIF_2025_REGIONAL_{lang.upper()}.txt").read_text(encoding="utf-8")
    parts = re.split(r"(?m)^\[\[page:(\d+)]]\s*$", text)
    return {int(parts[i]): tokens(parts[i + 1]) for i in range(1, len(parts) - 1, 2)}


class BM25:
    def __init__(self, docs: dict[int, list[str]]):
        self.ids = sorted(docs)
        self.tf = {i: Counter(docs[i]) for i in self.ids}
        self.len = {i: len(docs[i]) for i in self.ids}
        self.avg = sum(self.len.values()) / len(self.ids)
        df = Counter(t for i in self.ids for t in self.tf[i])
        n = len(self.ids)
        self.idf = {t: math.log(1 + (n - f + 0.5) / (f + 0.5)) for t, f in df.items()}

    def rank(self, query: list[str]) -> list[tuple[int, float]]:
        scores = []
        for i in self.ids:
            s = 0.0
            tf, dl = self.tf[i], self.len[i]
            for t in query:
                f = tf.get(t)
                if f:
                    s += self.idf[t] * f * (K1 + 1) / (f + K1 * (1 - B + B * dl / self.avg))
            scores.append((i, s))
        # Highest score first; ties (including all-zero) broken by page number, so the order is fixed.
        return sorted(scores, key=lambda x: (-x[1], x[0]))


def main() -> int:
    rows = load_rows()
    jobs = crosslang_jobs(rows)
    indexes = {}
    for lang in ("en", "hi", "kn"):
        docs = corpus(lang)
        indexes[lang] = BM25(docs)
        print(f"corpus {lang}: {len(docs)} pages, mean {indexes[lang].avg:.0f} tokens/page")

    per_query, by_dir = [], {}
    for j in jobs:
        gl, gp = j["gold"]
        idx = indexes[j["filter"]]
        ranked = idx.rank(tokens(j["query"]))
        matched = sum(1 for _, s in ranked if s > 0)
        order = [p for p, s in ranked if s > 0]   # pages with no shared term are not "retrieved"
        rank = order.index(gp) + 1 if (gl == j["filter"] and gp in order) else None
        by_dir.setdefault(j["direction"], []).append((rank, len(idx.ids), matched))
        per_query.append([j["direction"], j["row"], f"{gl}:p{gp}", rank or "", matched, order[:10]])

    out = []
    for d in DIRECTIONS:
        recs = by_dir.get(d, [])
        if not recs:
            continue
        n_pages = recs[0][1]
        line = [d, len(recs), n_pages]
        for k in CROSS_CUTS:
            hit = sum(1 for r, _, _ in recs if r and r <= k) / len(recs)
            line += [f"{hit / k:.3f}", f"{hit:.3f}", f"{min(k, n_pages) / n_pages:.3f}"]
        mrr = sum(1 / r for r, _, _ in recs if r) / len(recs)
        no_match = sum(1 for _, _, m in recs if m == 0)
        line += [f"{mrr:.3f}", no_match]
        out.append(line)

    TABLES.mkdir(parents=True, exist_ok=True)
    head = ["direction(query>pages)", "n_queries", "pages_in_corpus"]
    for k in CROSS_CUTS:
        head += [f"precision@{k}", f"hit@{k}", f"random_hit@{k}"]
    head += ["mrr", "queries_sharing_no_term_with_any_page"]
    with open(TABLES / "lexical_baseline_page_retrieval.csv", "w", newline="", encoding="utf-8") as f:
        w = csv.writer(f, lineterminator="\n")
        w.writerow(head)
        w.writerows(out)
    with open(TABLES / "lexical_baseline_per_query.csv", "w", newline="", encoding="utf-8") as f:
        w = csv.writer(f, lineterminator="\n")
        w.writerow(["direction", "id", "gold", "gold_rank", "pages_matching_any_term", "top10_pages"])
        for r in per_query:
            w.writerow(r[:5] + [" ".join(map(str, r[5]))])
    for line in out:
        print(dict(zip(head, line)))
    print(f"wrote {(TABLES / 'lexical_baseline_page_retrieval.csv').relative_to(ROOT)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
