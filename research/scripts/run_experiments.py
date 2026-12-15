"""Run Experiments A / B / C and compute their metrics (KV-153, KV-100, KV-129, KV-073, KV-097).

Design: research/EXPERIMENTS.md. Every number this script writes comes from the cached raw
records in research/results/raw/; nothing is estimated. When a step cannot run (backend down,
no login, no Groq key), it says NOT COMPUTED with the reason, and the metrics stay NOT COMPUTED.

Steps (run in this order; each one reuses what earlier runs cached):

    python research/scripts/run_experiments.py answers      # A/B/C answers + retrieved chunks
    python research/scripts/run_experiments.py crosslang    # KV-097 retrieval-only runs
    python research/scripts/run_experiments.py judge        # KV-100 / KV-129 LLM judge (Groq)
    python research/scripts/run_experiments.py metrics      # tables + summary
    python research/scripts/run_experiments.py manual-sheet # KV-073 manual_eval_20.csv

Backend steps need a running backend with the sources ingested (research/scripts/ingest_sources.py)
and any registered user: KV_EVAL_EMAIL / KV_EVAL_PASSWORD (or --email / --password).
The judge step needs GROQ_API_KEY.

Raw cache (JSON lines, one record per call, appended; a key that already has an "ok" record is
skipped on the next run, an "error" record is retried):
    research/results/raw/answers_{A,B,C}_{en,hi,kn}.jsonl
    research/results/raw/crosslang_retrieval.jsonl
    research/results/raw/judge_{A,B,C}_{en,hi,kn}.jsonl
"""
from __future__ import annotations

import argparse
import csv
import datetime as dt
import json
import math
import os
import random
import re
import subprocess
import sys
import time
from pathlib import Path
from urllib import error, request

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(Path(__file__).resolve().parent))
from validate_datasets import Pages  # noqa: E402  (visible-area page text, Kruti Dev digit fix)

DS = ROOT / "docs" / "research" / "datasets"
SRC = ROOT / "docs" / "agricultural_sources"
RESULTS = ROOT / "research" / "results"
RAW = RESULTS / "raw"
TABLES = RESULTS / "tables"
PROMPTS = ROOT / "research" / "prompts"
PROPS = ROOT / "backend" / "src" / "main" / "resources" / "application.properties"

LANGS = ("en", "hi", "kn")
MODES = ("A", "B", "C")
MODE_NAMES = {"A": "LLM only", "B": "RAG, English chunks only", "C": "Multilingual RAG (language filter + fallback)"}
JUDGE_VERSION = "judge_answer_v1"
CONTROL_JUDGE_VERSION = "judge_control_v1"
CROSS_K = 10            # retrieval-only runs fetch 10 and are cut to @1/@4/@10
CROSS_CUTS = (1, 4, 10)
NC = "NOT COMPUTED"

# Chunk title written by research/scripts/ingest_sources.py for each knowledge-base file.
KB_TITLE = {
    "en": "ICAR Kharif Agro-Advisories for Farmers 2025",
    "hi": "ICAR Kharif Agro-Advisories for Farmers 2025 - Hindi (regional edition, OCR)",
    "kn": "ICAR Kharif Agro-Advisories for Farmers 2025 - Kannada (regional edition, OCR)",
}


# ----------------------------------------------------------------------------- dataset

def load_rows() -> dict[str, list[dict]]:
    out = {}
    for lang in LANGS:
        with open(DS / f"eval_{lang}.csv", encoding="utf-8") as f:
            out[lang] = list(csv.DictReader(f))
    return out


def page_no(row: dict) -> int | None:
    m = re.match(r"PDF page (\d+)", row["source_page_or_section"])
    return int(m.group(1)) if m else None


def gold(row: dict) -> tuple[str, int] | None:
    """(knowledge-base language, PDF page) of the page the reference answer was written from."""
    if row["answerable"] != "true":
        return None
    p = page_no(row)
    if p is None:
        return None
    if row["source_document"] == "ICAR_KHARIF_2025_EN":
        return ("en", p)
    if row["source_document"] == "ICAR_KHARIF_2025_REGIONAL":
        return (row["language"], p)
    return None


def english_parallel(row: dict) -> str:
    return row.get("parallel_en") or row.get("translated_from") or ""


def is_relevant(cit: dict, g: tuple[str, int]) -> bool:
    lang, page = g
    return cit.get("title") == KB_TITLE[lang] and cit.get("page") == page


# ----------------------------------------------------------------------------- cache

def read_jsonl(path: Path) -> list[dict]:
    if not path.exists():
        return []
    with open(path, encoding="utf-8") as f:
        return [json.loads(line) for line in f if line.strip()]


def latest_ok(path: Path) -> dict[str, dict]:
    """Last successful record per key (later records win)."""
    out = {}
    for r in read_jsonl(path):
        if r.get("status") == "ok":
            out[r["key"]] = r
    return out


def append_jsonl(path: Path, rec: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    with open(path, "a", encoding="utf-8") as f:
        f.write(json.dumps(rec, ensure_ascii=False) + "\n")


def now() -> str:
    return dt.datetime.now(dt.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def git_commit() -> str:
    try:
        return subprocess.run(["git", "-C", str(ROOT), "rev-parse", "--short", "HEAD"],
                              capture_output=True, text=True, check=True).stdout.strip()
    except Exception:
        return "unknown"


def configured(prop: str) -> str:
    try:
        for line in PROPS.read_text(encoding="utf-8").splitlines():
            if line.startswith(prop + "="):
                return line.split("=", 1)[1].strip()
    except OSError:
        pass
    return "unknown"


# ----------------------------------------------------------------------------- HTTP with backoff

class Fatal(Exception):
    """A failure retrying will not fix (bad credentials, validation error)."""


def call_json(url: str, body: dict | None, headers: dict, timeout: float, retries: int) -> dict:
    data = json.dumps(body).encode("utf-8") if body is not None else None
    hdrs = {"Content-Type": "application/json", "Accept": "application/json",
            "User-Agent": "KrishiVaani-Research/1.0", **headers}
    delay = 2.0
    for attempt in range(retries + 1):
        req = request.Request(url, data=data, headers=hdrs, method="POST" if data is not None else "GET")
        try:
            with request.urlopen(req, timeout=timeout) as resp:
                return json.loads(resp.read().decode("utf-8"))
        except error.HTTPError as e:
            detail = e.read().decode("utf-8", "replace")[:300]
            if e.code in (400, 401, 403, 404, 422):
                raise Fatal(f"HTTP {e.code}: {detail}") from e
            wait = e.headers.get("Retry-After")
            if e.code == 429 and wait and wait.replace(".", "", 1).isdigit() and float(wait) > 120:
                raise Fatal(f"Daily rate limit (Retry-After={wait}s): {detail}") from e
            if e.code == 429 and e.headers.get("x-ratelimit-remaining-requests") == "0":
                raise Fatal(f"Daily rate limit exhausted: {detail}") from e
            if attempt == retries:
                raise RuntimeError(f"HTTP {e.code} after {retries} retries: {detail}") from e
            sleep = float(wait) if wait and wait.replace(".", "", 1).isdigit() else delay
        except (error.URLError, TimeoutError, ConnectionError) as e:
            if attempt == retries:
                raise RuntimeError(f"{type(e).__name__} after {retries} retries: {e}") from e
            sleep = delay
        time.sleep(sleep + random.uniform(0, 1))
        delay = min(delay * 2, 120)
    raise RuntimeError("unreachable")


def login(base: str, email: str, password: str, timeout: float) -> str:
    data = call_json(f"{base}/api/auth/login", {"email": email, "password": password}, {}, timeout, 2)
    token = data.get("token")
    if not token:
        raise Fatal(f"login returned no token: {data.get('message')}")
    return token


def backend_session(args) -> tuple[str, dict]:
    base = args.base_url.rstrip("/")
    if not (args.email and args.password):
        raise Fatal("set KV_EVAL_EMAIL and KV_EVAL_PASSWORD (any registered user) or pass --email/--password")
    try:
        token = login(base, args.email, args.password, args.timeout)
    except (Fatal, RuntimeError) as e:
        raise Fatal(f"cannot log in to {base}: {e}") from e
    return base, {"Authorization": f"Bearer {token}"}


# ----------------------------------------------------------------------------- step: answers

def cmd_answers(args) -> int:
    rows = load_rows()
    try:
        base, auth = backend_session(args)
    except Fatal as e:
        print(f"{NC}: answers: {e}", file=sys.stderr)
        return 2
    meta = {"git_commit": git_commit(), "base_url": base,
            "chat_model": configured("spring.ai.openai.chat.options.model"),
            "embedding_model": configured("spring.ai.openai.embedding.model")}
    done = errors = 0
    for lang in args.langs:
        for mode in args.modes:
            path = RAW / f"answers_{mode}_{lang}.jsonl"
            have = latest_ok(path)
            todo = [r for r in rows[lang] if r["id"] not in have][: args.limit or None]
            print(f"[answers] mode {mode} {lang}: {len(have)} cached, {len(todo)} to run")
            for r in todo:
                body = {"question": r["question"], "language": lang, "mode": mode}
                rec = {"key": r["id"], "id": r["id"], "mode": mode, "language": lang, "requested_at": now(), **meta}
                try:
                    resp = call_json(f"{base}/api/v1/research/evaluate", body, auth, args.timeout, args.retries)
                    rec.update(status="ok", response=resp.get("data"))
                    done += 1
                except Fatal as e:
                    rec.update(status="error", error=str(e))
                    errors += 1
                    append_jsonl(path, rec)
                    print(f"  {r['id']}: {e}", file=sys.stderr)
                    if "HTTP 401" in str(e) or "HTTP 403" in str(e):
                        return 2
                    continue
                except RuntimeError as e:
                    rec.update(status="error", error=str(e))
                    errors += 1
                    print(f"  {r['id']}: {e}", file=sys.stderr)
                append_jsonl(path, rec)
                time.sleep(args.pause)
    print(f"[answers] ok={done} errors={errors}")
    return 0 if errors == 0 else 1


# ----------------------------------------------------------------------------- step: crosslang (KV-097)

def crosslang_jobs(rows: dict[str, list[dict]]) -> list[dict]:
    """Retrieval-only runs. Each job: query text, language filter, gold page, pairing info."""
    en = {r["id"]: r for r in rows["en"]}
    jobs = []
    for r in rows["en"]:
        g = gold(r)
        if g:
            jobs.append({"key": f"en>en|{r['id']}", "direction": "en>en", "row": r["id"], "query": r["question"],
                         "filter": "en", "gold": g})
    for lang in ("hi", "kn"):
        for r in rows[lang]:
            par = en.get(english_parallel(r))
            g_own = gold(r)
            if g_own:   # retrieval against the row's own gold page (English page for translated rows)
                job = {"key": f"{lang}>{g_own[0]}|{r['id']}", "direction": f"{lang}>{g_own[0]}",
                       "row": r["id"], "query": r["question"], "filter": g_own[0], "gold": g_own}
                if g_own[0] == "en" and par:
                    job["parallel"] = par["id"]
                jobs.append(job)
            if par and gold(par):
                g_en = gold(par)
                if g_own != g_en:   # native rows: query in hi/kn, look in English chunks
                    jobs.append({"key": f"{lang}>en|{r['id']}", "direction": f"{lang}>en", "row": r["id"],
                                 "query": r["question"], "filter": "en", "gold": g_en, "parallel": par["id"]})
                if g_own and g_own[0] == lang:   # English parallel question, look in hi/kn chunks
                    jobs.append({"key": f"en>{lang}|{r['id']}", "direction": f"en>{lang}", "row": r["id"],
                                 "query": par["question"], "filter": lang, "gold": g_own, "parallel": par["id"]})
    return jobs


def cmd_crosslang(args) -> int:
    rows = load_rows()
    try:
        base, auth = backend_session(args)
    except Fatal as e:
        print(f"{NC}: crosslang: {e}", file=sys.stderr)
        return 2
    path = RAW / "crosslang_retrieval.jsonl"
    have = latest_ok(path)
    todo = [j for j in crosslang_jobs(rows) if j["key"] not in have][: args.limit or None]
    print(f"[crosslang] {len(have)} cached, {len(todo)} to run")
    errors = 0
    for j in todo:
        body = {"query": j["query"], "languageFilter": j["filter"], "topK": CROSS_K,
                "crossLingualFallback": False}
        rec = {**j, "gold": list(j["gold"]), "requested_at": now(), "git_commit": git_commit(), "top_k": CROSS_K}
        try:
            resp = call_json(f"{base}/api/v1/research/retrieve", body, auth, args.timeout, args.retries)
            rec.update(status="ok", citations=(resp.get("data") or {}).get("citations", []))
        except (Fatal, RuntimeError) as e:
            rec.update(status="error", error=str(e))
            errors += 1
            print(f"  {j['key']}: {e}", file=sys.stderr)
        append_jsonl(path, rec)
        time.sleep(args.pause)
    print(f"[crosslang] errors={errors}")
    return 0 if errors == 0 else 1


# ----------------------------------------------------------------------------- step: judge (KV-100 / KV-129)

GROQ_URL = "https://api.groq.com/openai/v1/chat/completions"


def page_evidence(pages: Pages, row: dict) -> tuple[str, str]:
    """Visible text of the gold page, or a note why it is left out."""
    p = page_no(row)
    doc = row["source_document"]
    if p is None or doc not in pages.docs:
        return "(not available)", "none"
    if doc == "ICAR_KHARIF_2025_REGIONAL" and p in pages.legacy:
        # Kruti Dev text layer reads as Latin gibberish; the judge would be misled by it.
        return "(not included: this page's text layer uses a legacy Hindi font)", f"{doc} PDF page {p}"
    text = pages.text(doc, p).strip()
    cap = 4000 if doc == "ICAR_KHARIF_2025_REGIONAL" else 6000
    return (text[:cap] if text else "(empty text layer)"), f"{doc} PDF page {p}"


def fill(template: str, values: dict) -> str:
    for k, v in values.items():
        template = template.replace("{" + k + "}", v)
    return template


def parse_judge(text: str) -> dict:
    m = re.search(r"\{.*\}", text or "", re.S)
    if not m:
        raise ValueError("no JSON object in judge output")
    obj = json.loads(m.group(0))
    for k in ("hallucination", "abstained"):
        if not isinstance(obj.get(k), bool):
            raise ValueError(f"judge field {k} is not a boolean")
    for k in ("relevance", "correctness"):
        if k in obj and not (isinstance(obj[k], int) and 1 <= obj[k] <= 5):
            raise ValueError(f"judge field {k} out of range: {obj[k]!r}")
    return obj


def cmd_judge(args) -> int:
    key = os.environ.get("GROQ_API_KEY")
    if not key:
        print(f"{NC}: judge: GROQ_API_KEY is not set", file=sys.stderr)
        return 2
    rows = load_rows()
    by_id = {lang: {r["id"]: r for r in rows[lang]} for lang in LANGS}
    docs = {d["document_id"]: d for d in json.load(open(SRC / "metadata" / "documents.json", encoding="utf-8"))["documents"]}
    pages = Pages(docs)
    tmpl = (PROMPTS / f"{JUDGE_VERSION}.txt").read_text(encoding="utf-8")
    ctl = (PROMPTS / f"{CONTROL_JUDGE_VERSION}.txt").read_text(encoding="utf-8")
    errors = judged = 0
    for lang in args.langs:
        for mode in args.modes:
            answers = latest_ok(RAW / f"answers_{mode}_{lang}.jsonl")
            path = RAW / f"judge_{mode}_{lang}.jsonl"
            have = latest_ok(path)
            todo = [a for k, a in answers.items() if f"{k}|{args.judge_model}" not in have][: args.limit or None]
            print(f"[judge] mode {mode} {lang}: {len(answers)} answers, {len(have)} judged, {len(todo)} to judge")
            for a in todo:
                row = by_id[lang][a["id"]]
                answer = (a.get("response") or {}).get("answer", "")
                if len(answer) > 4000:
                    answer = answer[:4000] + "\n...[truncated to fit judge context]"
                control = row["answerable"] != "true"
                if control:
                    version = CONTROL_JUDGE_VERSION
                    prompt = fill(ctl, {"language": lang, "question": row["question"],
                                        "reference_answer": row["notes"], "answer": answer})
                    source = "none"
                else:
                    version = JUDGE_VERSION
                    page_text, source = page_evidence(pages, row)
                    prompt = fill(tmpl, {"language": lang, "question": row["question"],
                                         "reference_answer": row["reference_answer"], "source": source,
                                         "page_text": page_text, "answer": answer})
                body = {"model": args.judge_model, "temperature": 0, "max_tokens": 1024,
                        "response_format": {"type": "json_object"},
                        "messages": [{"role": "user", "content": prompt}]}
                rec = {"key": f"{a['id']}|{args.judge_model}", "id": a["id"], "mode": mode, "language": lang,
                       "judge_model": args.judge_model, "prompt_version": version, "evidence_source": source,
                       "control": control, "requested_at": now()}
                try:
                    try:
                        resp = call_json(GROQ_URL, body, {"Authorization": f"Bearer {key}"}, args.timeout, args.retries)
                    except Fatal as e:
                        if "json_validate_failed" not in str(e):
                            raise
                        retry_body = dict(body, temperature=0.3, max_tokens=1500)
                        resp = call_json(GROQ_URL, retry_body, {"Authorization": f"Bearer {key}"}, args.timeout, args.retries)
                    text = resp["choices"][0]["message"]["content"]
                    rec["raw_output"] = text
                    rec.update(status="ok", verdict=parse_judge(text))
                    judged += 1
                except (Fatal, RuntimeError, ValueError, KeyError, json.JSONDecodeError) as e:
                    rec.update(status="error", error=f"{type(e).__name__}: {e}")
                    errors += 1
                    print(f"  {a['id']}: {e}", file=sys.stderr)
                    if isinstance(e, Fatal) and ("HTTP 401" in str(e) or "HTTP 403" in str(e) or "Daily rate limit" in str(e)):
                        append_jsonl(path, rec)
                        return 2
                append_jsonl(path, rec)
                time.sleep(args.pause)
    print(f"[judge] ok={judged} errors={errors}")
    return 0 if errors == 0 else 1


# ----------------------------------------------------------------------------- statistics

def mean(xs):
    return sum(xs) / len(xs) if xs else None


def wilson(k: int, n: int, z: float = 1.959964) -> tuple[float, float] | None:
    if n == 0:
        return None
    p = k / n
    d = 1 + z * z / n
    c = (p + z * z / (2 * n)) / d
    h = z * math.sqrt(p * (1 - p) / n + z * z / (4 * n * n)) / d
    return (c - h, c + h)


def bootstrap_ci(xs, iters=10000, seed=0):
    if len(xs) < 2:
        return None
    rng = random.Random(seed)
    n = len(xs)
    ms = sorted(sum(xs[rng.randrange(n)] for _ in range(n)) / n for _ in range(iters))
    return (ms[int(0.025 * iters)], ms[int(0.975 * iters) - 1])


def signflip_p(diffs, iters=10000, seed=0):
    """Two-sided paired sign-flip permutation test on mean difference."""
    diffs = [d for d in diffs if d != 0]
    if not diffs:
        return 1.0
    obs = abs(sum(diffs))
    rng = random.Random(seed)
    hits = sum(1 for _ in range(iters) if abs(sum(d if rng.random() < 0.5 else -d for d in diffs)) >= obs - 1e-12)
    return (hits + 1) / (iters + 1)


def mcnemar_exact_p(b: int, c: int) -> float:
    n = b + c
    if n == 0:
        return 1.0
    k = min(b, c)
    tail = sum(math.comb(n, i) for i in range(k + 1)) / 2 ** n
    return min(1.0, 2 * tail)


def fmt(x, nd=3):
    return "" if x is None else (f"{x:.{nd}f}" if isinstance(x, float) else str(x))


# ----------------------------------------------------------------------------- step: metrics

def write_csv(path: Path, header: list[str], rows: list[list]) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    with open(path, "w", newline="", encoding="utf-8") as f:
        w = csv.writer(f, lineterminator="\n")
        w.writerow(header)
        w.writerows(rows)


def retrieval_scores(cits: list[dict], g: tuple[str, int], k: int) -> dict:
    top = cits[:k]
    rel = [is_relevant(c, g) for c in top]
    first = next((i + 1 for i, x in enumerate(rel) if x), None)
    return {"p_at_k": sum(rel) / k, "hit": 1.0 if any(rel) else 0.0, "rr": 1.0 / first if first else 0.0,
            "same_lang_doc": (sum(1 for c in top if c.get("title") == KB_TITLE[g[0]]) / len(top)) if top else None,
            "n_returned": len(top)}


def cmd_metrics(args) -> int:
    rows = load_rows()
    by_id = {lang: {r["id"]: r for r in rows[lang]} for lang in LANGS}

    # KV-153: retrieval quality of B and C at the production K, per language and row origin.
    ret_rows = []
    per_q = []
    for lang in LANGS:
        for mode in ("B", "C"):
            ans = latest_ok(RAW / f"answers_{mode}_{lang}.jsonl")
            for origin in ("all", "native_source", "machine_translated_needs_review"):
                scored = []
                fallback = 0
                for k_, a in ans.items():
                    row = by_id[lang][a["id"]]
                    g = gold(row)
                    if not g or (origin != "all" and row["translation_status"] != origin):
                        continue
                    resp = a["response"] or {}
                    k = resp.get("topK") or 4
                    s = retrieval_scores(resp.get("citations") or [], g, k)
                    scored.append(s)
                    fallback += 1 if resp.get("crossLingualFallbackUsed") else 0
                    if origin == "all":
                        per_q.append([lang, mode, a["id"], row["translation_status"], f"{g[0]}:p{g[1]}", k,
                                      s["n_returned"], fmt(s["p_at_k"]), int(s["hit"]), fmt(s["rr"]),
                                      int(bool(resp.get("crossLingualFallbackUsed")))])
                if origin != "all" and lang == "en":
                    continue
                if not scored:
                    ret_rows.append([lang, mode, origin, 0] + [f"{NC}: no cached {mode} answers for {lang}"] + [""] * 6)
                    continue
                n = len(scored)
                hits = int(sum(s["hit"] for s in scored))
                ci = wilson(hits, n)
                ret_rows.append([lang, mode, origin, n, fmt(mean([s["p_at_k"] for s in scored])),
                                 fmt(hits / n), f"{fmt(ci[0])}-{fmt(ci[1])}",
                                 fmt(mean([s["rr"] for s in scored])),
                                 fmt(mean([s["same_lang_doc"] for s in scored if s["same_lang_doc"] is not None])),
                                 fmt(mean([s["n_returned"] for s in scored]), 2), fallback])
    write_csv(TABLES / "kv153_retrieval_precision_recall.csv",
              ["language", "experiment", "rows", "n_questions", "precision_at_k", "recall_at_k_(=hit_rate)",
               "recall_95ci_wilson", "mrr", "share_from_gold_document", "mean_chunks_returned",
               "cross_lingual_fallbacks"], ret_rows)
    write_csv(TABLES / "kv153_retrieval_per_question.csv",
              ["language", "experiment", "id", "translation_status", "gold", "k", "returned", "precision_at_k",
               "hit", "reciprocal_rank", "fallback_used"], per_q)

    # KV-097: cross-language retrieval.
    cl = latest_ok(RAW / "crosslang_retrieval.jsonl")
    cl_rows = []
    groups: dict[str, list[dict]] = {}
    for rec in cl.values():
        groups.setdefault(rec["direction"], []).append(rec)
    directions = ["en>en", "hi>hi", "hi>en", "en>hi", "kn>kn", "kn>en", "en>kn"]
    for d in directions:
        recs = groups.get(d, [])
        if not recs:
            cl_rows.append([d, 0] + [f"{NC}: no cached retrieval runs for {d}"] + [""] * (len(CROSS_CUTS) * 2 - 1))
            continue
        line = [d, len(recs)]
        for k in CROSS_CUTS:
            sc = [retrieval_scores(r["citations"], tuple(r["gold"]), k) for r in recs]
            line += [fmt(mean([s["p_at_k"] for s in sc])), fmt(mean([s["hit"] for s in sc]))]
        cl_rows.append(line)
    write_csv(TABLES / "kv097_crosslang_precision_at_k.csv",
              ["direction(query>chunks)", "n"] + [f"{m}@{k}" for k in CROSS_CUTS for m in ("precision", "hit")],
              cl_rows)
    # Paired view: the same rows queried in-language vs across languages.
    pair_rows = []
    for lang in ("hi", "kn"):
        for a, b in ((f"{lang}>en", "en>en"), (f"en>{lang}", f"{lang}>{lang}")):
            A = {r["row"]: r for r in groups.get(a, [])}
            if b == "en>en":
                B = {}
                for r in groups.get(a, []):
                    m = cl.get(f"en>en|{r.get('parallel')}")
                    if m:
                        B[r["row"]] = m
            else:
                B = {r["row"]: r for r in groups.get(b, [])}
            common = sorted(set(A) & set(B))
            if not common:
                pair_rows.append([a, b, 0, f"{NC}: no paired cached runs", "", "", ""])
                continue
            pa = [retrieval_scores(A[i]["citations"], tuple(A[i]["gold"]), 4)["p_at_k"] for i in common]
            pb = [retrieval_scores(B[i]["citations"], tuple(B[i]["gold"]), 4)["p_at_k"] for i in common]
            diffs = [x - y for x, y in zip(pa, pb)]
            pair_rows.append([a, b, len(common), fmt(mean(pa)), fmt(mean(pb)), fmt(mean(diffs)),
                              fmt(signflip_p(diffs), 4)])
    write_csv(TABLES / "kv097_crosslang_paired.csv",
              ["cross_direction", "in_language_direction", "n_pairs", "cross_precision@4",
               "in_language_precision@4", "mean_difference", "signflip_p_two_sided"], pair_rows)

    # KV-100 / KV-129: judged answer quality.
    q_rows, per_judge = [], []
    judged: dict[tuple[str, str], dict[str, dict]] = {}
    for lang in LANGS:
        for mode in MODES:
            j = {k.split("|")[0]: v for k, v in latest_ok(RAW / f"judge_{mode}_{lang}.jsonl").items()
                 if k.endswith("|" + args.judge_model)}
            judged[(lang, mode)] = j
            ans = [v for v in j.values() if not v["control"]]
            ctl = [v for v in j.values() if v["control"]]
            for v in j.values():
                vd = v["verdict"]
                per_judge.append([lang, mode, v["id"], int(v["control"]), vd.get("relevance", ""),
                                  vd.get("correctness", ""), int(vd["hallucination"]), int(vd["abstained"]),
                                  v["prompt_version"], v["judge_model"]])
            if not ans:
                q_rows.append([lang, mode, 0, f"{NC}: no cached judge verdicts for {mode}/{lang}"] + [""] * 7)
                continue
            rel = [v["verdict"]["relevance"] for v in ans]
            cor = [v["verdict"]["correctness"] for v in ans]
            hal = sum(1 for v in ans if v["verdict"]["hallucination"])
            abst = sum(1 for v in ans if v["verdict"]["abstained"])
            rci, cci, hci = bootstrap_ci(rel), bootstrap_ci(cor), wilson(hal, len(ans))
            ctl_ok = sum(1 for v in ctl if v["verdict"]["abstained"] and not v["verdict"]["hallucination"])
            q_rows.append([lang, mode, len(ans), fmt(mean(rel)), f"{fmt(rci[0])}-{fmt(rci[1])}" if rci else "",
                           fmt(mean(cor)), f"{fmt(cci[0])}-{fmt(cci[1])}" if cci else "",
                           fmt(hal / len(ans)), f"{fmt(hci[0])}-{fmt(hci[1])}", fmt(abst / len(ans)),
                           f"{ctl_ok}/{len(ctl)}" if ctl else "n/a"])
    write_csv(TABLES / "kv100_kv129_answer_quality.csv",
              ["language", "experiment", "n_answerable_judged", "relevance_mean_1to5", "relevance_95ci_bootstrap",
               "correctness_mean_1to5", "correctness_95ci_bootstrap", "hallucination_rate",
               "hallucination_95ci_wilson", "abstention_rate", "controls_correctly_abstained"], q_rows)
    write_csv(TABLES / "kv100_kv129_per_question.csv",
              ["language", "experiment", "id", "control", "relevance", "correctness", "hallucination",
               "abstained", "prompt_version", "judge_model"], per_judge)

    # Paired comparisons (H1 vs H0): same questions, two experiments.
    cmp_rows = []
    for lang in LANGS:
        for x, y in (("B", "A"), ("C", "A"), ("C", "B")):
            X, Y = judged[(lang, x)], judged[(lang, y)]
            common = sorted(i for i in set(X) & set(Y) if not X[i]["control"])
            if not common:
                cmp_rows.append([lang, f"{x} vs {y}", 0, f"{NC}: no paired judge verdicts"] + [""] * 5)
                continue
            dc = [X[i]["verdict"]["correctness"] - Y[i]["verdict"]["correctness"] for i in common]
            dr = [X[i]["verdict"]["relevance"] - Y[i]["verdict"]["relevance"] for i in common]
            b = sum(1 for i in common if X[i]["verdict"]["hallucination"] and not Y[i]["verdict"]["hallucination"])
            c = sum(1 for i in common if not X[i]["verdict"]["hallucination"] and Y[i]["verdict"]["hallucination"])
            cmp_rows.append([lang, f"{x} vs {y}", len(common), fmt(mean(dc)), fmt(signflip_p(dc), 4),
                             fmt(mean(dr)), fmt(signflip_p(dr), 4), f"{b}/{c}", fmt(mcnemar_exact_p(b, c), 4)])
    write_csv(TABLES / "experiment_paired_tests.csv",
              ["language", "comparison", "n_pairs", "correctness_mean_diff", "correctness_signflip_p",
               "relevance_mean_diff", "relevance_signflip_p", "hallucination_only_first/only_second",
               "hallucination_mcnemar_exact_p"], cmp_rows)

    # Latency from the answer runs.
    lat_rows = []
    for lang in LANGS:
        for mode in MODES:
            ans = latest_ok(RAW / f"answers_{mode}_{lang}.jsonl")
            tot = sorted((a["response"] or {}).get("totalLatencyMs", 0) for a in ans.values())
            if not tot:
                lat_rows.append([lang, mode, 0, f"{NC}: no cached answers", "", ""])
                continue
            lat_rows.append([lang, mode, len(tot), fmt(mean(tot), 1), tot[len(tot) // 2],
                             tot[min(len(tot) - 1, int(0.95 * len(tot)))]])
    write_csv(TABLES / "experiment_latency_ms.csv",
              ["language", "experiment", "n", "mean_ms", "median_ms", "p95_ms"], lat_rows)

    computed = {"retrieval_kv153": any(r[3] != 0 for r in ret_rows),
                "crosslang_kv097": any(r[1] != 0 for r in cl_rows),
                "answer_quality_kv100_kv129": any(r[2] != 0 for r in q_rows)}
    summary = {"generated_at": now(), "git_commit": git_commit(), "judge_model": args.judge_model,
               "computed": computed,
               "tables": ["kv153_retrieval_precision_recall.csv", "kv153_retrieval_per_question.csv",
                          "kv097_crosslang_precision_at_k.csv", "kv097_crosslang_paired.csv",
                          "kv100_kv129_answer_quality.csv", "kv100_kv129_per_question.csv",
                          "experiment_paired_tests.csv", "experiment_latency_ms.csv"]}
    if not any(computed.values()):
        summary["status"] = (f"{NC}: no cached experiment runs in research/results/raw/. Run the 'answers', "
                             "'crosslang' and 'judge' steps against a backend with the sources ingested.")
    (RESULTS / "experiment_summary.json").write_text(json.dumps(summary, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(summary, indent=2))
    return 0


# ----------------------------------------------------------------------------- step: manual-sheet (KV-073)

MANUAL_PLAN = {"en": 7, "hi": 7, "kn": 6}
MIN_NATIVE = 2


def cmd_manual_sheet(args) -> int:
    """20 questions with fixed seed, spread across languages and categories; score columns left blank."""
    rows = load_rows()
    rng = random.Random(args.seed)
    picked = []
    for lang, n in MANUAL_PLAN.items():
        pool = [r for r in rows[lang] if r["answerable"] == "true"]
        by_cat: dict[str, list[dict]] = {}
        for r in pool:
            by_cat.setdefault(r["category"], []).append(r)
        cats = sorted(by_cat)
        rng.shuffle(cats)
        chosen = []
        while len(chosen) < n:   # round-robin over categories so one category cannot dominate
            for c in cats:
                left = [r for r in by_cat[c] if r not in chosen]
                if left and len(chosen) < n:
                    chosen.append(rng.choice(left))
        if lang != "en":   # at least MIN_NATIVE native-source rows, replacing translated ones from the end
            natives = [r for r in pool if r["translation_status"] == "native_source" and r not in chosen]
            i = len(chosen) - 1
            while sum(r["translation_status"] == "native_source" for r in chosen) < MIN_NATIVE and natives and i >= 0:
                if chosen[i]["translation_status"] != "native_source":
                    chosen[i] = natives.pop(rng.randrange(len(natives)))
                i -= 1
        picked += sorted(chosen, key=lambda r: r["id"])

    answers = {(lang, m): latest_ok(RAW / f"answers_{m}_{lang}.jsonl") for lang in LANGS for m in MODES}
    header = ["eval_no", "id", "language", "translation_status", "category", "question", "reference_answer",
              "source_document", "source_page_or_section"]
    for m in MODES:
        header += [f"answer_{m}", f"relevance_{m}_1to5", f"correctness_{m}_1to5", f"hallucination_{m}_0or1"]
    header += ["evaluator", "evaluated_on", "evaluator_notes"]
    out = []
    for i, r in enumerate(picked, 1):
        line = [i, r["id"], r["language"], r["translation_status"], r["category"], r["question"],
                r["reference_answer"], r["source_document"], r["source_page_or_section"]]
        for m in MODES:
            a = answers[(r["language"], m)].get(r["id"])
            text = (a["response"] or {}).get("answer", "") if a else f"{NC}: experiment {m} not run yet"
            line += [text, "", "", ""]
        line += ["", "", ""]
        out.append(line)
    path = RESULTS / "manual_eval_20.csv"
    write_csv(path, header, out)
    print(f"wrote {path.relative_to(ROOT)}: {len(out)} rows "
          + ", ".join(f"{l}={sum(1 for r in picked if r['language'] == l)}" for l in LANGS))
    return 0


# ----------------------------------------------------------------------------- CLI

def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("step", choices=["answers", "crosslang", "judge", "metrics", "manual-sheet"])
    ap.add_argument("--base-url", default=os.environ.get("KV_BASE_URL", "http://localhost:8080"))
    ap.add_argument("--email", default=os.environ.get("KV_EVAL_EMAIL"))
    ap.add_argument("--password", default=os.environ.get("KV_EVAL_PASSWORD"))
    ap.add_argument("--langs", nargs="*", choices=LANGS, default=list(LANGS))
    ap.add_argument("--modes", nargs="*", choices=MODES, default=list(MODES))
    ap.add_argument("--limit", type=int, default=0, help="run at most N new items per group (0 = all)")
    ap.add_argument("--retries", type=int, default=5)
    ap.add_argument("--timeout", type=float, default=120)
    ap.add_argument("--pause", type=float, default=0.5, help="seconds between calls (rate limits)")
    ap.add_argument("--judge-model", default=os.environ.get("KV_JUDGE_MODEL", "openai/gpt-oss-120b"))
    ap.add_argument("--seed", type=int, default=73, help="manual-sheet sampling seed")
    args = ap.parse_args()
    return {"answers": cmd_answers, "crosslang": cmd_crosslang, "judge": cmd_judge,
            "metrics": cmd_metrics, "manual-sheet": cmd_manual_sheet}[args.step](args)


if __name__ == "__main__":
    sys.exit(main())
