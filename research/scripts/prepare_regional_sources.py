"""OCR the Hindi and Kannada sections of the ICAR regional edition (KV-094 / KV-095 prep).

Why OCR: in ICAR-Kharif-Agro-Advisories-for-Farmers-2025 (regional edition) the Hindi sections of
most states are set in the legacy Kruti Dev font, whose text layer extracts as Latin characters
("fdlkuksa dks lykg"), and the Unicode Hindi/Kannada sections lose or scramble conjuncts
("ಪಿತಿ" for "ಪ್ರತಿ"). OCR reads the rendered page instead, so it recovers readable Unicode text.
OCR still makes mistakes, notably in numbers and variety codes, so every output is marked
"ocr_unreviewed" and the per-page confidence is reported.

Input : the PDF + docs/agricultural_sources/metadata/regional_edition_page_map.csv
        (rows with in_kb_scope=yes and language in --languages)
Output: <out-dir>/ICAR_KHARIF_2025_REGIONAL_<LANG>.txt   one file per language; each original page
                                                         starts with a "[[page:N]]" line, which
                                                         DocumentIngestionPipeline turns into the
                                                         chunk's page metadata
        <out-dir>/ocr_quality_report.csv                 per page: section, chars, script share,
                                                         mean Tesseract word confidence
Cache : <cache-dir>/p<N>_<lang>.txt / .tsv, so re-runs only OCR missing pages.

Requires: pdftoppm (poppler-utils) and tesseract with the 'hin', 'kan' and 'eng' models.

Usage (repo root):
    python research/scripts/prepare_regional_sources.py --workers 4
"""

from __future__ import annotations

import argparse
import csv
import datetime as dt
import os
import shutil
import statistics
import subprocess
import sys
import tempfile
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

REPO = Path(__file__).resolve().parents[2]
DEFAULT_PDF = REPO / "docs/agricultural_sources/raw/ICAR/Regional_Languages/ICAR-Kharif-Agro-Advisories-for-Farmers-2025__multi-language (1).pdf"
DEFAULT_MAP = REPO / "docs/agricultural_sources/metadata/regional_edition_page_map.csv"
DEFAULT_OUT = REPO / "docs/agricultural_sources/processed"

TESSERACT_LANG = {"hi": "hin+eng", "kn": "kan+eng"}
SCRIPT_RANGE = {"hi": (0x0900, 0x097F), "kn": (0x0C80, 0x0CFF)}


def pages_in_scope(map_csv: Path, languages: list[str]) -> list[tuple[int, str, str]]:
    """(page, language, section) for every in-scope page of the requested languages."""
    out = []
    with map_csv.open(encoding="utf-8") as fh:
        for row in csv.DictReader(fh):
            if row["in_kb_scope"].strip().lower() != "yes" or row["language"] not in languages:
                continue
            for page in range(int(row["page_start"]), int(row["page_end"]) + 1):
                out.append((page, row["language"], row["section"]))
    return out


def ocr_page(pdf: Path, page: int, lang: str, cache: Path, dpi: int) -> tuple[str, list[float]]:
    """OCR one page (cached). Returns (text, word confidences)."""
    txt_path = cache / f"p{page:03d}_{lang}.txt"
    tsv_path = cache / f"p{page:03d}_{lang}.tsv"
    if not (txt_path.exists() and tsv_path.exists()):
        with tempfile.TemporaryDirectory() as tmp:
            prefix = Path(tmp) / "page"
            subprocess.run(["pdftoppm", "-r", str(dpi), "-f", str(page), "-l", str(page), "-png", str(pdf), str(prefix)],
                           check=True, capture_output=True)
            image = next(Path(tmp).glob("page*.png"))
            base = Path(tmp) / "ocr"
            # One OpenMP thread per tesseract process: parallelism comes from --workers,
            # and letting each process spawn its own thread pool oversubscribes the CPU.
            env = {**os.environ, "OMP_THREAD_LIMIT": "1"}
            subprocess.run(["tesseract", str(image), str(base), "-l", TESSERACT_LANG[lang], "--psm", "3", "txt", "tsv"],
                           check=True, capture_output=True, env=env)
            shutil.copy(base.with_suffix(".txt"), txt_path)
            shutil.copy(base.with_suffix(".tsv"), tsv_path)
    text = txt_path.read_text(encoding="utf-8")
    confs = []
    with tsv_path.open(encoding="utf-8") as fh:
        for row in csv.DictReader(fh, delimiter="\t", quoting=csv.QUOTE_NONE):
            try:
                conf = float(row.get("conf", "-1"))
            except ValueError:
                continue
            if conf >= 0 and (row.get("text") or "").strip():
                confs.append(conf)
    return text, confs


def script_share(text: str, lang: str) -> float:
    lo, hi = SCRIPT_RANGE[lang]
    letters = [c for c in text if c.isalpha() or 0x0900 <= ord(c) <= 0x0DFF]
    if not letters:
        return 0.0
    return sum(1 for c in letters if lo <= ord(c) <= hi) / len(letters)


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--pdf", type=Path, default=DEFAULT_PDF)
    ap.add_argument("--page-map", type=Path, default=DEFAULT_MAP)
    ap.add_argument("--out-dir", type=Path, default=DEFAULT_OUT)
    ap.add_argument("--cache-dir", type=Path, default=DEFAULT_OUT / ".ocr_cache")
    ap.add_argument("--languages", nargs="+", default=["hi", "kn"], choices=sorted(TESSERACT_LANG))
    ap.add_argument("--dpi", type=int, default=300)
    ap.add_argument("--workers", type=int, default=2)
    ap.add_argument("--min-script-share", type=float, default=0.5,
                    help="leave out pages where fewer than this share of letters are in the target script "
                         "(section-boundary pages that mostly hold another state's language)")
    args = ap.parse_args()

    for tool in ("pdftoppm", "tesseract"):
        if shutil.which(tool) is None:
            print(f"NOT COMPUTED: '{tool}' is not installed", file=sys.stderr)
            return 2
    if not args.pdf.exists():
        print(f"NOT COMPUTED: PDF not found: {args.pdf}", file=sys.stderr)
        return 2

    args.out_dir.mkdir(parents=True, exist_ok=True)
    args.cache_dir.mkdir(parents=True, exist_ok=True)
    pages = pages_in_scope(args.page_map, args.languages)
    print(f"OCR of {len(pages)} pages ({', '.join(args.languages)}) at {args.dpi} dpi, {args.workers} workers")

    def work(item):
        page, lang, section = item
        text, confs = ocr_page(args.pdf, page, lang, args.cache_dir, args.dpi)
        return page, lang, section, text, confs

    with ThreadPoolExecutor(max_workers=args.workers) as pool:
        results = sorted(pool.map(work, pages), key=lambda r: r[0])

    report_rows = []
    by_lang: dict[str, list[tuple[int, str, str]]] = {}
    for page, lang, section, text, confs in results:
        share = script_share(text, lang)
        keep = share >= args.min_script_share
        by_lang.setdefault(lang, [])
        if keep:
            by_lang[lang].append((page, section, text))
        report_rows.append({
            "page": page, "language": lang, "section": section,
            "ocr_chars": len(text.strip()),
            "target_script_share": round(share, 3),
            "mean_word_confidence": round(statistics.mean(confs), 1) if confs else "",
            "words": len(confs),
            "review_status": "ocr_unreviewed" if keep else f"excluded_target_script_below_{args.min_script_share}",
        })

    today = dt.date.today().isoformat()
    for lang, items in by_lang.items():
        out = args.out_dir / f"ICAR_KHARIF_2025_REGIONAL_{lang.upper()}.txt"
        with out.open("w", encoding="utf-8") as fh:
            fh.write(f"# Source: {args.pdf.name}\n")
            fh.write("# Publisher: Indian Council of Agricultural Research (ICAR), Kharif Agro-Advisories for Farmers 2025 (regional languages edition)\n")
            fh.write(f"# Content: OCR (Tesseract {TESSERACT_LANG[lang]}, {args.dpi} dpi) of the pages mapped to '{lang}' in regional_edition_page_map.csv, generated {today}\n")
            fh.write("# Status: ocr_unreviewed - numbers, doses and variety names must be checked against the PDF page\n")
            fh.write("# Each [[page:N]] line starts the text of PDF page N.\n")
            for page, section, text in items:
                fh.write(f"\n[[page:{page}]]\n{text.strip()}\n")
        print(f"wrote {out.relative_to(REPO)} ({len(items)} pages)")

    report = args.out_dir / "ocr_quality_report.csv"
    with report.open("w", newline="", encoding="utf-8") as fh:
        writer = csv.DictWriter(fh, fieldnames=list(report_rows[0].keys()), lineterminator="\n")
        writer.writeheader()
        writer.writerows(report_rows)
    print(f"wrote {report.relative_to(REPO)}")
    for lang in args.languages:
        confs = [r["mean_word_confidence"] for r in report_rows if r["language"] == lang and r["mean_word_confidence"] != ""]
        shares = [r["target_script_share"] for r in report_rows if r["language"] == lang]
        kept = [r for r in report_rows if r["language"] == lang and r["review_status"] == "ocr_unreviewed"]
        if confs:
            print(f"{lang}: pages OCR'd={len(shares)} kept={len(kept)} "
                  f"median page confidence (all)={statistics.median(confs):.1f} "
                  f"median page confidence (kept)={statistics.median(r['mean_word_confidence'] for r in kept):.1f} "
                  f"median target-script share (all)={statistics.median(shares):.3f}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
