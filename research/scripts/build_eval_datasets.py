"""KV-150 / KV-151 / KV-152 / KV-099: write the unified evaluation datasets.

  docs/research/datasets/eval_en.csv  100 rows (ENQ001-ENQ100) from raw_english_agricultural_questions.csv
  docs/research/datasets/eval_hi.csv  100 rows (HIQ001-HIQ100): native Hindi rows first, then translations
  docs/research/datasets/eval_kn.csv  100 rows (KNQ001-KNQ100): native Kannada rows first, then translations

Row content lives in research/datasets_src/*.py; this script only assembles it.
Run research/scripts/build_english_dataset.py first if the English rows changed.
"""
import csv
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "research" / "datasets_src"))
import hi_native_rows  # noqa: E402
import hi_translated_rows  # noqa: E402
import kn_native_rows  # noqa: E402
import kn_translated_rows  # noqa: E402

DS = ROOT / "docs" / "research" / "datasets"
COLS = ["id", "language", "question", "reference_answer", "source_document", "source_page_or_section",
        "crop", "category", "difficulty", "translation_status", "answerable", "translated_from",
        "parallel_en", "region", "notes"]
CROP = {"Paddy": "Rice", "Fodder (Bajra/Jowar)": "Pearl Millet"}
REGIONAL = "ICAR_KHARIF_2025_REGIONAL"


def english_rows():
    with open(DS / "raw_english_agricultural_questions.csv", encoding="utf-8") as f:
        return list(csv.DictReader(f))


def en_eval(raw):
    out = []
    for r in raw:
        ans = r["answerable_from_source"] == "true"
        out.append(dict(
            id=r["question_id"], language="en", question=r["question_en"], reference_answer=r["expected_answer"],
            source_document=r["source_doc_id"],
            source_page_or_section=(f"PDF page {r['source_page']}" if ans else "none (unanswerable control)"),
            crop=CROP.get(r["crop"], r["crop"]), category=r["topic"], difficulty=r["difficulty"],
            translation_status="native_source", answerable=str(ans).lower(), translated_from="", parallel_en="",
            region=r["region"], notes=r["notes"]))
    return out


def translated(prefix, lang, start, table, raw_by_id):
    out = []
    for i, (enq, (q, a)) in enumerate(sorted(table.items()), start):
        r = raw_by_id[enq]
        assert r["answerable_from_source"] == "true", enq
        out.append(dict(
            id=f"{prefix}{i:03d}", language=lang, question=q, reference_answer=a, source_document=r["source_doc_id"],
            source_page_or_section=f"PDF page {r['source_page']}", crop=CROP.get(r["crop"], r["crop"]),
            category=r["topic"], difficulty=r["difficulty"], translation_status="machine_translated_needs_review",
            answerable="true", translated_from=enq, parallel_en=enq, region=r["region"],
            notes="Machine translation of the English question and answer; numbers and names kept as in English."))
    return out


def native_hi():
    out = []
    for i, (page, par, state, crop, cat, diff, q, a) in enumerate(hi_native_rows.ROWS, 1):
        out.append(dict(
            id=f"HIQ{i:03d}", language="hi", question=q, reference_answer=a, source_document=REGIONAL,
            source_page_or_section=f"PDF page {page} (Hindi, {state})", crop=crop, category=cat, difficulty=diff,
            translation_status="native_source", answerable="true", translated_from="", parallel_en=par, region=state,
            notes="Written from the Hindi page; numbers checked against the page's own text layer."))
    return out


def native_kn():
    out = []
    for i, (page, par, crop, cat, diff, q, a) in enumerate(kn_native_rows.ROWS, 1):
        note = "Written from the Kannada page; numbers checked against the page's visible text."
        for (np, start), extra in kn_native_rows.NOTES.items():
            if np == page and q.startswith(start):
                note += " " + extra
        out.append(dict(
            id=f"KNQ{i:03d}", language="kn", question=q, reference_answer=a, source_document=REGIONAL,
            source_page_or_section=f"PDF page {page} (Kannada, Karnataka)", crop=crop, category=cat,
            difficulty=diff, translation_status="native_source", answerable="true", translated_from="",
            parallel_en=par, region="Karnataka", notes=note))
    return out


def write(name, rows):
    with open(DS / name, "w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=COLS, lineterminator="\n")
        w.writeheader()
        w.writerows(rows)
    print(f"{name}: {len(rows)} rows")


def main():
    raw = english_rows()
    by_id = {r["question_id"]: r for r in raw}
    hi_nat = native_hi()
    kn_nat = native_kn()
    for nat, table in ((hi_nat, hi_translated_rows.T), (kn_nat, kn_translated_rows.T)):
        overlap = {r["parallel_en"] for r in nat if r["parallel_en"]} & set(table)
        assert not overlap, f"translated rows duplicate native rows: {overlap}"
    write("eval_en.csv", en_eval(raw))
    write("eval_hi.csv", hi_nat + translated("HIQ", "hi", len(hi_nat) + 1, hi_translated_rows.T, by_id))
    write("eval_kn.csv", kn_nat + translated("KNQ", "kn", len(kn_nat) + 1, kn_translated_rows.T, by_id))


if __name__ == "__main__":
    main()
