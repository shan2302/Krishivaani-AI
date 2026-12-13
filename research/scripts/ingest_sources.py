#!/usr/bin/env python3
"""Ingest the on-disk agricultural sources into a running KrishiVaani backend (KV-094 / KV-095).

What it uploads (only files that exist on disk; nothing is downloaded):

  * ICAR Kharif 2025 English PDF                      -> language=en
  * ICAR Kharif 2025 regional edition, Hindi OCR text -> language=hi
  * ICAR Kharif 2025 regional edition, Kannada OCR    -> language=kn

The raw multi-language PDF is *not* uploaded: most of its Hindi pages use a legacy
Kruti Dev font that extracts as Latin gibberish and its Kannada text layer has broken
conjuncts (see docs/agricultural_sources/metadata/regional_edition_page_map.csv).
The HI/KN text files come from research/scripts/prepare_regional_sources.py.

Every run records database counts before and after (total vectors, vectors per
language, documents) and appends a section to docs/task-evidence/ingestion_runs.md.
No number is written that was not read from the database or the API.

Upload needs a user whose role is ADMIN. Register one through /api/auth/register and
promote it in SQL, for example:

    UPDATE users SET role = 'ADMIN' WHERE email = 'admin@example.org';

Usage (from the repository root):

    KV_ADMIN_EMAIL=... KV_ADMIN_PASSWORD=... \\
    PGHOST=localhost PGUSER=postgres PGPASSWORD=postgres PGDATABASE=krishivaani \\
    python research/scripts/ingest_sources.py --base-url http://localhost:8080

    python research/scripts/ingest_sources.py --dry-run    # show what would be uploaded
"""
from __future__ import annotations

import argparse
import datetime as dt
import json
import os
import subprocess
import sys
import time
import uuid
from pathlib import Path
from urllib import error, request

ROOT = Path(__file__).resolve().parents[2]
SOURCES = ROOT / "docs" / "agricultural_sources"
LOG_MD = ROOT / "docs" / "task-evidence" / "ingestion_runs.md"

MANIFEST = [
    {
        "file": SOURCES / "raw/ICAR/English/ICAR-En-Kharif-Agro-Advisories-for-Farmers-2025.pdf",
        "title": "ICAR Kharif Agro-Advisories for Farmers 2025",
        "category": "agro-advisory",
        "source": "ICAR",
        "sourceUrl": "https://www.icar.org.in/en/icar-kharif-agro-advisories-farmers-2025",
        "language": "en",
        "task": "baseline",
    },
    {
        "file": SOURCES / "processed/ICAR_KHARIF_2025_REGIONAL_HI.txt",
        "title": "ICAR Kharif Agro-Advisories for Farmers 2025 - Hindi (regional edition, OCR)",
        "category": "agro-advisory",
        "source": "ICAR",
        "sourceUrl": "https://icar.org.in/sites/default/files/Circulars/ICAR-Kharif-Agro-Advisories-for-Farmers-2025__multi-language.pdf",
        "language": "hi",
        "task": "KV-094",
    },
    {
        "file": SOURCES / "processed/ICAR_KHARIF_2025_REGIONAL_KN.txt",
        "title": "ICAR Kharif Agro-Advisories for Farmers 2025 - Kannada (regional edition, OCR)",
        "category": "agro-advisory",
        "source": "ICAR",
        "sourceUrl": "https://icar.org.in/sites/default/files/Circulars/ICAR-Kharif-Agro-Advisories-for-Farmers-2025__multi-language.pdf",
        "language": "kn",
        "task": "KV-095",
    },
]

COUNT_SQL = {
    "vectors_total": "SELECT count(*) FROM agricultural_vectors",
    "vectors_by_language": "SELECT k || '=' || n FROM (SELECT coalesce(metadata->>'language','<none>') AS k, "
                           "count(*) AS n FROM agricultural_vectors GROUP BY 1) t ORDER BY k",
    "vectors_by_title": "SELECT k || '=' || n FROM (SELECT coalesce(metadata->>'title','<none>') AS k, "
                        "count(*) AS n FROM agricultural_vectors GROUP BY 1) t ORDER BY k",
    "documents_total": "SELECT count(*) FROM agricultural_documents",
}


def db_counts() -> dict[str, str]:
    """Read counts with psql (connection from the standard PG* environment variables)."""
    out: dict[str, str] = {}
    for key, sql in COUNT_SQL.items():
        try:
            res = subprocess.run(["psql", "-X", "-A", "-t", "-c", sql], capture_output=True, text=True, timeout=60)
        except (OSError, subprocess.TimeoutExpired) as exc:
            out[key] = f"NOT COMPUTED: psql failed ({exc})"
            continue
        if res.returncode != 0:
            out[key] = f"NOT COMPUTED: {res.stderr.strip().splitlines()[-1] if res.stderr.strip() else 'psql error'}"
        else:
            out[key] = "; ".join(line for line in res.stdout.strip().splitlines() if line) or "0"
    return out


def http_json(req: request.Request, timeout: float) -> dict:
    with request.urlopen(req, timeout=timeout) as resp:
        return json.loads(resp.read().decode("utf-8"))


def login(base: str, email: str, password: str) -> str:
    body = json.dumps({"email": email, "password": password}).encode()
    req = request.Request(f"{base}/api/auth/login", data=body, headers={"Content-Type": "application/json"})
    data = http_json(req, 30)
    token = data.get("token")
    if not token:
        raise RuntimeError(f"login returned no token: {data.get('message')}")
    return token


def multipart(fields: dict[str, str], file_path: Path) -> tuple[bytes, str]:
    boundary = uuid.uuid4().hex
    parts: list[bytes] = []
    for name, value in fields.items():
        parts.append(f'--{boundary}\r\nContent-Disposition: form-data; name="{name}"\r\n\r\n{value}\r\n'.encode())
    ctype = "application/pdf" if file_path.suffix.lower() == ".pdf" else "text/plain; charset=utf-8"
    parts.append(
        f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="{file_path.name}"\r\n'
        f"Content-Type: {ctype}\r\n\r\n".encode()
    )
    parts.append(file_path.read_bytes())
    parts.append(f"\r\n--{boundary}--\r\n".encode())
    return b"".join(parts), f"multipart/form-data; boundary={boundary}"


def upload(base: str, token: str, item: dict, retries: int, timeout: float) -> dict:
    fields = {k: item[k] for k in ("title", "category", "source", "sourceUrl", "language")}
    body, ctype = multipart(fields, item["file"])
    delay = 5.0
    for attempt in range(1, retries + 1):
        req = request.Request(f"{base}/api/v1/knowledge/upload", data=body,
                              headers={"Content-Type": ctype, "Authorization": f"Bearer {token}"})
        try:
            return http_json(req, timeout)
        except error.HTTPError as exc:
            detail = exc.read().decode("utf-8", "replace")[:500]
            if exc.code in (429, 502, 503, 504) and attempt < retries:
                print(f"  HTTP {exc.code}; retry {attempt}/{retries - 1} in {delay:.0f}s", file=sys.stderr)
                time.sleep(delay)
                delay *= 2
                continue
            raise RuntimeError(f"HTTP {exc.code}: {detail}") from exc
        except error.URLError as exc:
            if attempt < retries:
                time.sleep(delay)
                delay *= 2
                continue
            raise RuntimeError(f"connection failed: {exc.reason}") from exc
    raise RuntimeError("unreachable")


def append_log(started: str, base: str, before: dict, after: dict, results: list[dict]) -> None:
    LOG_MD.parent.mkdir(parents=True, exist_ok=True)
    new_file = not LOG_MD.exists()
    with LOG_MD.open("a", encoding="utf-8") as fh:
        if new_file:
            fh.write("# Ingestion runs (KV-094 / KV-095)\n\n"
                     "Appended by `research/scripts/ingest_sources.py`. Every count below was read from the "
                     "database by that script during the run; nothing is typed in by hand.\n")
        fh.write(f"\n## Run {started}\n\n- Backend: `{base}`\n\n")
        fh.write("| Count | Before | After |\n|---|---|---|\n")
        for key in COUNT_SQL:
            fh.write(f"| {key} | {before.get(key, '')} | {after.get(key, '')} |\n")
        fh.write("\n| Task | File | Language | Result |\n|---|---|---|---|\n")
        for r in results:
            fh.write(f"| {r['task']} | `{r['file']}` | {r['language']} | {r['result']} |\n")


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--base-url", default=os.environ.get("KV_BASE_URL", "http://localhost:8080"))
    ap.add_argument("--email", default=os.environ.get("KV_ADMIN_EMAIL"))
    ap.add_argument("--password", default=os.environ.get("KV_ADMIN_PASSWORD"))
    ap.add_argument("--only", choices=["en", "hi", "kn"], nargs="*", help="upload only these languages")
    ap.add_argument("--retries", type=int, default=4)
    ap.add_argument("--timeout", type=float, default=1800, help="seconds per upload (embedding is slow)")
    ap.add_argument("--dry-run", action="store_true")
    args = ap.parse_args()

    items = [m for m in MANIFEST if not args.only or m["language"] in args.only]
    for m in items:
        state = "present" if m["file"].exists() else "MISSING"
        print(f"[{m['task']}] {m['language']} {state}: {m['file'].relative_to(ROOT)}")
    if args.dry_run:
        return 0
    if not (args.email and args.password):
        print("NOT COMPUTED: set KV_ADMIN_EMAIL and KV_ADMIN_PASSWORD (an ADMIN user)", file=sys.stderr)
        return 2

    started = dt.datetime.now(dt.timezone.utc).strftime("%Y-%m-%d %H:%M UTC")
    base = args.base_url.rstrip("/")
    before = db_counts()
    print("before:", json.dumps(before, ensure_ascii=False))
    results = []
    try:
        token = login(base, args.email, args.password)
    except Exception as exc:  # noqa: BLE001 - reported, not hidden
        print(f"NOT COMPUTED: login failed: {exc}", file=sys.stderr)
        return 3
    for m in items:
        rel = str(m["file"].relative_to(ROOT))
        if not m["file"].exists():
            results.append({**m, "file": rel, "result": "NOT COMPUTED: file missing"})
            continue
        t0 = time.monotonic()
        try:
            resp = upload(base, token, m, args.retries, args.timeout)
            data = resp.get("data") or {}
            summary = ", ".join(f"{k}={v}" for k, v in data.items() if isinstance(v, (int, float, str)) and k != "title")
            results.append({**m, "file": rel, "result": f"ok in {time.monotonic() - t0:.0f}s ({summary})"})
        except Exception as exc:  # noqa: BLE001
            results.append({**m, "file": rel, "result": f"FAILED: {exc}"[:300]})
        print(f"[{m['task']}] {results[-1]['result']}")
    after = db_counts()
    print("after:", json.dumps(after, ensure_ascii=False))
    append_log(started, base, before, after, results)
    print(f"logged to {LOG_MD.relative_to(ROOT)}")
    return 0 if all(not r["result"].startswith(("FAILED", "NOT")) for r in results) else 1


if __name__ == "__main__":
    sys.exit(main())
