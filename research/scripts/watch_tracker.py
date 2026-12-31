"""Live terminal progress monitor for the trilingual Field Survey A/B/C evaluation."""
from __future__ import annotations

import argparse
import json
import os
import sys
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RAW = ROOT / "research" / "results" / "raw" / "field_surveys"
MODES = ("A", "B", "C")
LANGS = ("en", "hi", "kn")
TOTAL_PER_CELL = 28


def read_counts() -> tuple[dict, dict, int]:
    ans: dict[tuple[str, str], int] = {}
    jdg: dict[tuple[str, str], int] = {}
    errs = 0
    for prefix, store in (("answers", ans), ("judge", jdg)):
        for m in MODES:
            for l in LANGS:
                p = RAW / f"{prefix}_{m}_{l}.jsonl"
                ok_keys = set()
                if p.exists():
                    for line in p.read_text(encoding="utf-8", errors="replace").splitlines():
                        if not line.strip():
                            continue
                        try:
                            rec = json.loads(line)
                            if rec.get("status") == "ok":
                                ok_keys.add(rec.get("key"))
                            else:
                                errs += 1
                        except Exception:
                            pass
                store[(m, l)] = len(ok_keys)
    return ans, jdg, errs


def bar(done: int, total: int = TOTAL_PER_CELL, width: int = 16) -> str:
    fill = int(round((done / total) * width)) if total else 0
    return "[" + "#" * fill + "-" * (width - fill) + f"] {done:2d}/{total}"


def render(start_time: float, start_total: int) -> bool:
    ans, jdg, errs = read_counts()
    a_tot = sum(ans.values())
    j_tot = sum(jdg.values())
    done_tot = a_tot + j_tot
    max_tot = len(MODES) * len(LANGS) * TOTAL_PER_CELL * 2
    elapsed = max(1.0, time.time() - start_time)
    rate = (done_tot - start_total) / elapsed * 60.0
    eta_s = f"{(max_tot - done_tot) / (rate / 60.0) / 60.0:.1f} min" if rate > 0.2 else "calculating..."

    os.system("cls" if os.name == "nt" else "clear")
    print("=" * 72)
    print(f" KrishiVaani AI - Field Survey Eval Live Tracker  ({time.strftime('%H:%M:%S')})")
    print(f" Answers: {a_tot}/252  |  Judged (qwen/qwen3.8-27b): {j_tot}/252  |  Retries/Errs: {errs}")
    print(f" Throughput: {rate:.1f} calls/min  |  Est. Remaining: {eta_s}")
    print("=" * 72)
    print(f"{'Mode':<6} {'Lang':<5} {'Answers':<25} {'Judged':<25}")
    print("-" * 72)
    for m in MODES:
        for l in LANGS:
            print(f" {m:<5} {l:<5} {bar(ans[(m, l)]):<25} {bar(jdg[(m, l)]):<25}")
    print("-" * 72)
    if a_tot == 252 and j_tot == 252:
        print(" COMPLETE! Check research/results/tables/field_survey_experiment_comparison.csv")
        return True
    print(" Press Ctrl+C to stop watching (background job keeps running).")
    return False


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--interval", type=float, default=3.0)
    ap.add_argument("--once", action="store_true")
    args = ap.parse_args()

    ans0, jdg0, _ = read_counts()
    start_total = sum(ans0.values()) + sum(jdg0.values())
    start_time = time.time()

    if args.once:
        render(start_time, start_total)
        return 0

    try:
        while True:
            finished = render(start_time, start_total)
            if finished:
                break
            time.sleep(args.interval)
    except KeyboardInterrupt:
        print("\nStopped tracker.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
