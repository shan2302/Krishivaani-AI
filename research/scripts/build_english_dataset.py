"""KV-150: rebuild the raw English evaluation dataset (ENQ001-ENQ100).

Starts from the 50-row baseline as committed at --baseline-rev, applies the
page-checked corrections in research/datasets_src/en_corrections.py, appends
ENQ051-ENQ100 from research/datasets_src/en_new_rows.py, and writes:

  docs/research/datasets/raw_english_agricultural_questions.csv   (13-column schema, unchanged)
  docs/research/datasets/english_corrections_log.csv              (one row per changed field)

Re-running gives the same output: the baseline is always read from git.
"""
import argparse
import csv
import io
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "research" / "datasets_src"))
from en_corrections import C  # noqa: E402
from en_new_rows import ROWS, CONTROLS  # noqa: E402

REL = "docs/research/datasets/raw_english_agricultural_questions.csv"
DOC_ID = "ICAR_KHARIF_2025_EN"
DOC_TITLE = "ICAR Kharif Agro-Advisories for Farmers 2025"
COLS = ["question_id", "question_en", "topic", "crop", "region", "season", "expected_answer",
        "source_doc_id", "source_title", "source_page", "answerable_from_source", "difficulty", "notes"]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--baseline-rev", default="69a897c")
    a = ap.parse_args()
    raw = subprocess.run(["git", "show", f"{a.baseline_rev}:{REL}"], cwd=ROOT, check=True,
                         capture_output=True).stdout.decode("utf-8")
    rows = list(csv.DictReader(io.StringIO(raw)))
    assert len(rows) == 50 and list(rows[0].keys()) == COLS

    log = []
    for r in rows:
        fix = C.get(r["question_id"], {})
        for field, new in fix.items():
            if r[field] != new:
                log.append(dict(question_id=r["question_id"], field=field, old_value=r[field], new_value=new,
                                evidence=f"{DOC_ID} PDF page {fix.get('source_page', r['source_page'])} (visible text)"))
                r[field] = new
        if fix and any(l["question_id"] == r["question_id"] for l in log):
            changed = sorted({l["field"] for l in log if l["question_id"] == r["question_id"]})
            r["notes"] = (r["notes"].rstrip() + f" [KV-150 2026-12-13: corrected {', '.join(changed)} against the cited page.]").strip()

    for qid, q, topic, crop, region, ans, page, diff, note in ROWS:
        rows.append(dict(question_id=qid, question_en=q, topic=topic, crop=crop, region=region, season="Kharif",
                         expected_answer=ans, source_doc_id=DOC_ID, source_title=DOC_TITLE, source_page=str(page),
                         answerable_from_source="true", difficulty=diff,
                         notes=(note + " " if note else "") + "Added for KV-150; answer taken from the cited page."))
    for qid, q, topic, crop, region, diff, note in CONTROLS:
        rows.append(dict(question_id=qid, question_en=q, topic=topic, crop=crop, region=region, season="Kharif",
                         expected_answer="", source_doc_id=DOC_ID, source_title=DOC_TITLE, source_page="",
                         answerable_from_source="false", difficulty=diff, notes=note))

    ids = [r["question_id"] for r in rows]
    assert ids == [f"ENQ{i:03d}" for i in range(1, 101)], "IDs must run ENQ001-ENQ100 in order"

    with open(ROOT / REL, "w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=COLS, lineterminator="\n")
        w.writeheader()
        w.writerows(rows)
    with open(ROOT / "docs/research/datasets/english_corrections_log.csv", "w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=["question_id", "field", "old_value", "new_value", "evidence"], lineterminator="\n")
        w.writeheader()
        w.writerows(log)
    print(f"rows={len(rows)} corrected_fields={len(log)} corrected_rows={len({l['question_id'] for l in log})}")


if __name__ == "__main__":
    main()
