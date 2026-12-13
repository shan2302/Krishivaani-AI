"""Validate the evaluation datasets eval_en.csv, eval_hi.csv and eval_kn.csv (KV-150/151/152/099).

Checks
  1. schema: exact column list
  2. counts: rows per file, id pattern ENQ/HIQ/KNQ + 3 digits, unique ids, language column
  3. duplicates: identical questions (after normalising case/space/punctuation) within a file,
     and translated rows that repeat a native row's English parallel
  4. sources: source_document is listed in docs/agricultural_sources/metadata/documents.json, its file is
     on disk, the cited PDF page exists; every answerable row has a page and a reference answer;
     unanswerable rows have an empty reference answer
  5. script: share of letters in the expected script (Latin for en, Devanagari U+0900-097F for hi,
     Kannada U+0C80-0CFF for kn) in question and reference answer is at least --min-script-share
  6. translation_status is native_source or machine_translated_needs_review, and translated rows name
     an answerable English source row
  7. grounding: every number in an answerable reference answer occurs in the visible text of the
     cited page (pdfplumber, page box only). Regional pages in the legacy Kruti Dev font write a
     decimal point as '-' and a range dash as '&'; these are converted before comparing. For
     translated rows the numbers must also be a subset of the English original's answer.

Exit status is 1 if any check fails. Usage:
  python research/scripts/validate_datasets.py [--report docs/research/datasets/validation_report.txt]
"""
import argparse
import csv
import io
import json
import re
import sys
import unicodedata
from collections import Counter
from contextlib import redirect_stdout
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
DS = ROOT / "docs" / "research" / "datasets"
SRC = ROOT / "docs" / "agricultural_sources"
COLS = ["id", "language", "question", "reference_answer", "source_document", "source_page_or_section",
        "crop", "category", "difficulty", "translation_status", "answerable", "translated_from",
        "parallel_en", "region", "notes"]
FILES = {"en": ("eval_en.csv", "ENQ"), "hi": ("eval_hi.csv", "HIQ"), "kn": ("eval_kn.csv", "KNQ")}
STATUSES = {"native_source", "machine_translated_needs_review"}
DIFFICULTIES = {"easy", "medium", "hard"}
CATEGORIES = {
    "Crop selection and suitable growing conditions", "Sowing and planting practices",
    "Seed treatment and seed selection", "Fertilizer and nutrient management", "Irrigation and water management",
    "Pest and disease management", "Weed management", "Weather-related agricultural advice",
    "Harvesting and post-harvest practices", "Crop-specific seasonal advisories"}
SCRIPT = {"en": lambda c: c.isascii(), "hi": lambda c: "ऀ" <= c <= "ॿ",
          "kn": lambda c: "ಀ" <= c <= "೿"}
NUM = re.compile(r"\d+(?:\.\d+)?")


def letters(t):
    return [c for c in t if unicodedata.category(c).startswith("L") or unicodedata.category(c) in ("Mn", "Mc")]


def script_share(t, lang):
    ls = letters(t)
    return sum(SCRIPT[lang](c) for c in ls) / len(ls) if ls else 0.0


def norm_q(t):
    # keep letters, combining marks (Indic vowel signs) and digits; everything else separates words
    kept = "".join(c if unicodedata.category(c)[0] in "LMN" else " " for c in t.lower())
    return " ".join(kept.split())


def numbers(t):
    t = t.replace("–", "-").replace("—", "-")
    return NUM.findall(re.sub(r"(?<=\d),(?=\d{3}\b)", "", t))


def page_of(s):
    m = re.match(r"PDF page (\d+)", s)
    return int(m.group(1)) if m else None


def legacy_pages():
    """Regional-edition pages whose text layer is the Kruti Dev legacy font."""
    out = set()
    with open(SRC / "metadata" / "regional_edition_page_map.csv", encoding="utf-8") as f:
        for r in csv.DictReader(f):
            if r["text_encoding"].startswith("legacy font (Kruti Dev)"):
                out.update(range(int(r["page_start"]), int(r["page_end"]) + 1))
    return out


class Pages:
    def __init__(self, docs):
        self.docs, self.cache, self.legacy = docs, {}, legacy_pages()

    def text(self, doc, page):
        key = (doc, page)
        if key not in self.cache:
            import pdfplumber
            with pdfplumber.open(SRC / self.docs[doc]["file"]) as pdf:
                p = pdf.pages[page - 1]
                t = p.within_bbox(p.bbox).extract_text() or ""
            if doc == "ICAR_KHARIF_2025_REGIONAL" and page in self.legacy:
                t = re.sub(r"(?<=\d)-(?=\d)", ".", t)
                t = re.sub(r"(?<=\d)&(?=\d)", "-", t)
            self.cache[key] = t
        return self.cache[key]

    def numbers(self, doc, page):
        return set(numbers(self.text(doc, page)))


def validate(min_share, expect_rows):
    docs = {d["document_id"]: d for d in json.load(open(SRC / "metadata" / "documents.json", encoding="utf-8"))["documents"]}
    pages = Pages(docs)
    errors, warnings = [], []
    data = {}
    for lang, (name, prefix) in FILES.items():
        path = DS / name
        if not path.exists():
            errors.append(f"{name}: missing")
            continue
        with open(path, encoding="utf-8", newline="") as f:
            rd = csv.DictReader(f)
            if rd.fieldnames != COLS:
                errors.append(f"{name}: columns {rd.fieldnames} != {COLS}")
                continue
            data[lang] = list(rd)
    en_by_id = {r["id"]: r for r in data.get("en", [])}

    for lang, rows in data.items():
        name, prefix = FILES[lang]
        E = lambda msg: errors.append(f"{name}: {msg}")  # noqa: E731
        print(f"\n== {name}")
        if len(rows) != expect_rows:
            E(f"{len(rows)} rows, expected {expect_rows}")
        ids = [r["id"] for r in rows]
        for i in ids:
            if not re.fullmatch(prefix + r"\d{3}", i):
                E(f"bad id {i!r}")
        for i, c in Counter(ids).items():
            if c > 1:
                E(f"duplicate id {i}")
        for q, c in Counter(norm_q(r["question"]) for r in rows).items():
            if c > 1:
                E(f"duplicate question: {q[:80]}")
        native_par = {r["parallel_en"] for r in rows if r["translation_status"] == "native_source" and r["parallel_en"]}
        for r in rows:
            if r["translation_status"] != "native_source" and r["translated_from"] in native_par:
                E(f"{r['id']}: translation of {r['translated_from']} duplicates a native row")

        grounded = numeric = 0
        for r in rows:
            rid = r["id"]
            if r["language"] != lang:
                E(f"{rid}: language {r['language']!r}")
            if r["difficulty"] not in DIFFICULTIES:
                E(f"{rid}: difficulty {r['difficulty']!r}")
            if r["category"] not in CATEGORIES:
                E(f"{rid}: category {r['category']!r}")
            if r["translation_status"] not in STATUSES:
                E(f"{rid}: translation_status {r['translation_status']!r}")
            doc = docs.get(r["source_document"])
            if doc is None:
                E(f"{rid}: source_document {r['source_document']!r} not in documents.json")
                continue
            if not (SRC / doc["file"]).exists():
                E(f"{rid}: source file missing: {doc['file']}")
            for fld in ("question", "reference_answer"):
                if r[fld].strip():
                    s = script_share(r[fld], lang)
                    if s < min_share:
                        E(f"{rid}: {fld} script share {s:.2f} < {min_share} for {lang}")
            answerable = r["answerable"] == "true"
            if not answerable:
                if lang != "en":
                    E(f"{rid}: unanswerable rows are only expected in the English file")
                if r["reference_answer"].strip():
                    E(f"{rid}: unanswerable row has a reference answer")
                continue
            if not r["reference_answer"].strip():
                E(f"{rid}: empty reference_answer")
            page = page_of(r["source_page_or_section"])
            if page is None or not 1 <= page <= doc["pdf_pages"]:
                E(f"{rid}: bad page {r['source_page_or_section']!r}")
                continue
            if r["translation_status"] == "machine_translated_needs_review":
                src = en_by_id.get(r["translated_from"])
                if not src or src["answerable"] != "true":
                    E(f"{rid}: translated_from {r['translated_from']!r} is not an answerable English row")
                    continue
                if src["source_page_or_section"] != r["source_page_or_section"]:
                    E(f"{rid}: page differs from {src['id']}")
                extra = set(numbers(r["reference_answer"])) - set(numbers(src["reference_answer"]))
                if extra:
                    E(f"{rid}: numbers {sorted(extra)} not in English original {src['id']}")
                lost = set(numbers(src["reference_answer"])) - set(numbers(r["reference_answer"]))
                if lost:
                    warnings.append(f"{name}: {rid}: English numbers {sorted(lost)} not written as digits in translation")
            nums = numbers(r["reference_answer"])
            if nums:
                numeric += 1
                missing = sorted(set(nums) - pages.numbers(r["source_document"], page))
                if missing:
                    E(f"{rid}: numbers {missing} not found on {r['source_document']} p.{page}")
                else:
                    grounded += 1
        st = Counter(r["translation_status"] for r in rows)
        print(f"rows={len(rows)} answerable={sum(r['answerable'] == 'true' for r in rows)} "
              f"translation_status={dict(st)}")
        print(f"grounding: {grounded}/{numeric} answerable rows with numbers have all numbers on the cited page")
        print("categories:", dict(Counter(r["category"] for r in rows).most_common()))
        print("difficulty:", dict(Counter(r["difficulty"] for r in rows)))
        print("crops:", dict(Counter(r["crop"] or "(none)" for r in rows).most_common()))

    print()
    for w in warnings:
        print("WARN", w)
    for e in errors:
        print("FAIL", e)
    print("RESULT:", "PASS" if not errors else f"FAIL ({len(errors)} errors)")
    return 0 if not errors else 1


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--min-script-share", type=float, default=0.6)
    ap.add_argument("--expect-rows", type=int, default=100)
    ap.add_argument("--report", type=Path, help="also write the output to this file")
    a = ap.parse_args()
    buf = io.StringIO()
    with redirect_stdout(buf):
        rc = validate(a.min_script_share, a.expect_rows)
    out = buf.getvalue()
    print(out, end="")
    if a.report:
        a.report.write_text(out, encoding="utf-8")
    sys.exit(rc)


if __name__ == "__main__":
    main()
