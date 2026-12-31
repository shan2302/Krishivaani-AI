"""Run Experiments A / B / C, LLM-as-Judge (qwen/qwen3.8-27b), and Metrics on the
trilingual Field Survey + Anonymized Tea Estate Benchmark + Practical Supplement datasets.

Produces outputs matching research/results/tables/kv163_kv166_experiment_comparison.csv schema:
- research/results/tables/field_survey_experiment_comparison.csv
- research/results/tables/field_survey_retrieval_precision_recall.csv
- research/results/tables/field_survey_answer_quality.csv
- research/results/tables/field_survey_paired_tests.csv
"""
from __future__ import annotations

import argparse
import csv
import datetime as dt
import json
import os
import re
import sys
import threading
import time
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from urllib import error, request

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(Path(__file__).resolve().parent))
import run_experiments as rx  # noqa: E402

DS = ROOT / "docs" / "research" / "datasets"
SURVEY_DIR = ROOT / "docs" / "agricultural_sources" / "field_surveys"
RAW = ROOT / "research" / "results" / "raw" / "field_surveys"
TABLES = ROOT / "research" / "results" / "tables"
PROMPTS = ROOT / "research" / "prompts"

LANGS = ("en", "hi", "kn")
MODES = ("A", "B", "C")
DEFAULT_JUDGE = "qwen/qwen3.8-27b"

DOMAIN_FILES = {
    ("farmer_survey", "en"): SURVEY_DIR / "farmer_field_survey_en.txt",
    ("farmer_survey", "hi"): SURVEY_DIR / "farmer_field_survey_hi.txt",
    ("farmer_survey", "kn"): SURVEY_DIR / "farmer_field_survey_kn.txt",
    ("tea_estate", "en"): SURVEY_DIR / "tea_estate_benchmark_en.txt",
    ("tea_estate", "hi"): SURVEY_DIR / "tea_estate_benchmark_hi.txt",
    ("tea_estate", "kn"): SURVEY_DIR / "tea_estate_benchmark_kn.txt",
    ("practical_supplement", "en"): SURVEY_DIR / "practical_agronomy_and_scheme_supplement_en.txt",
    ("practical_supplement", "hi"): SURVEY_DIR / "practical_agronomy_and_scheme_supplement_hi.txt",
    ("practical_supplement", "kn"): SURVEY_DIR / "practical_agronomy_and_scheme_supplement_kn.txt",
}


def load_rows() -> dict[str, list[dict]]:
    out = {}
    for lang in LANGS:
        with open(DS / f"eval_field_surveys_{lang}.csv", encoding="utf-8") as f:
            out[lang] = list(csv.DictReader(f))
    return out


def gold_title(row: dict, mode: str) -> str | None:
    if row["answerable"] != "true":
        return None
    return row["gold_title_en"] if mode == "B" else row["gold_title_native"]


def is_relevant(cit: dict, expected_title: str) -> bool:
    return (cit.get("title") or "").strip() == expected_title.strip()


def call_json_retry(url: str, body: dict, headers: dict, timeout: float = 120, retries: int = 8) -> dict:
    last_err = None
    for attempt in range(retries):
        req = request.Request(
            url,
            data=json.dumps(body).encode("utf-8"),
            headers={"Content-Type": "application/json", "User-Agent": "Mozilla/5.0", **headers},
            method="POST",
        )
        try:
            with request.urlopen(req, timeout=timeout) as r:
                return json.loads(r.read().decode("utf-8"))
        except error.HTTPError as e:
            msg = e.read().decode("utf-8", "replace")
            if e.code == 429 or e.code >= 500:
                ra = e.headers.get("retry-after")
                wait_s = float(ra) + 1.0 if ra and ra.replace(".", "", 1).isdigit() else min(30.0, 3.0 * (attempt + 1))
                # Distinguish daily limit vs short TPM limit
                if "tokens per day" in msg.lower() or "requests per day" in msg.lower():
                    raise RuntimeError(f"DAILY_LIMIT HTTP {e.code}: {msg[:240]}")
                time.sleep(wait_s)
                last_err = RuntimeError(f"HTTP {e.code}: {msg[:240]}")
                continue
            raise RuntimeError(f"HTTP {e.code}: {msg[:300]}")
        except Exception as e:
            last_err = e
            time.sleep(min(15.0, 2.0 * (attempt + 1)))
    raise RuntimeError(f"Exhausted retries: {last_err}")


def cmd_answers(args) -> int:
    RAW.mkdir(parents=True, exist_ok=True)
    rows = load_rows()
    token = rx.login(args.base_url.rstrip("/"), args.email, args.password, args.timeout)
    auth = {"Authorization": f"Bearer {token}"}
    meta = {"git_commit": rx.git_commit(), "base_url": args.base_url}
    done = errors = 0
    for lang in args.langs:
        for mode in args.modes:
            path = RAW / f"answers_{mode}_{lang}.jsonl"
            have = rx.latest_ok(path)
            todo = [r for r in rows[lang] if r["id"] not in have][: args.limit or None]
            print(f"[answers] mode {mode} {lang} ({args.base_url}): {len(have)} cached, {len(todo)} to run", flush=True)
            for r in todo:
                body = {"question": r["question"], "language": lang, "mode": mode}
                rec = {"key": r["id"], "id": r["id"], "mode": mode, "language": lang, "requested_at": rx.now(), **meta}
                try:
                    resp = call_json_retry(f"{args.base_url.rstrip('/')}/api/v1/research/evaluate", body, auth, args.timeout, args.retries)
                    rec.update(status="ok", response=resp.get("data"))
                    done += 1
                except Exception as e:
                    rec.update(status="error", error=str(e))
                    errors += 1
                    print(f"  ERROR {r['id']}: {e}", file=sys.stderr, flush=True)
                rx.append_jsonl(path, rec)
                time.sleep(args.pause)
    print(f"[answers] done ok={done} errors={errors}", flush=True)
    return 0 if errors == 0 else 1


def load_evidence_text(row: dict) -> tuple[str, str]:
    if row["answerable"] != "true":
        return "(not available)", "none"
    p = DOMAIN_FILES.get((row["domain"], row["language"]))
    if p and p.exists():
        txt = p.read_text(encoding="utf-8").strip()
        if len(txt) <= 2600:
            return txt, p.name
        # Pick the best-matching ~2500-char window so TPM stays fast while matching the exact Q&A
        q_terms = {t for t in re.findall(r"\w{3,}", (row["question"] + " " + row["reference_answer"]).lower())}
        best_i, best_score = 0, -1
        for i in range(0, len(txt) - 2400 + 1, 500):
            win = txt[i : i + 2500].lower()
            score = sum(1 for t in q_terms if t in win)
            if score > best_score:
                best_score = score
                best_i = i
        return txt[best_i : best_i + 2500], p.name
    return "(not available)", "none"


def cmd_judge(args) -> int:
    RAW.mkdir(parents=True, exist_ok=True)
    env = {
        k.strip(): v.strip().strip('"').strip("'")
        for l in (ROOT / ".env").read_text(encoding="utf-8").splitlines()
        if "=" in l and not l.strip().startswith("#")
        for k, v in [l.split("=", 1)]
    }
    keys = [env[k] for k in ["GROQ_API_KEY", "GROQ_API_KEY_2", "GROQ_API_KEY_3", "GROQ_API_KEY_4", "GROQ_API_KEY_5"] if k in env]
    if not keys:
        raise RuntimeError("No GROQ_API_KEYs found in .env")

    rows = load_rows()
    by_id = {lang: {r["id"]: r for r in rows[lang]} for lang in LANGS}
    tmpl = (PROMPTS / f"{rx.JUDGE_VERSION}.txt").read_text(encoding="utf-8")
    ctl = (PROMPTS / f"{rx.CONTROL_JUDGE_VERSION}.txt").read_text(encoding="utf-8")

    jobs = []
    for lang in args.langs:
        for mode in args.modes:
            answers = rx.latest_ok(RAW / f"answers_{mode}_{lang}.jsonl")
            path = RAW / f"judge_{mode}_{lang}.jsonl"
            have = rx.latest_ok(path)
            todo = [a for k, a in answers.items() if f"{k}|{args.judge_model}" not in have][: args.limit or None]
            print(f"[judge] mode {mode} {lang}: {len(answers)} answers, {len(have)} judged, {len(todo)} queued", flush=True)
            for a in todo:
                jobs.append((lang, mode, path, a))

    write_lock = threading.Lock()
    count_lock = threading.Lock()
    stats = {"judged": 0, "errors": 0}

    def run_worker(worker_id: int) -> None:
        my_jobs = jobs[worker_id::len(keys)]
        primary_key = keys[worker_id]
        for lang, mode, path, a in my_jobs:
            row = by_id[lang][a["id"]]
            answer = (a.get("response") or {}).get("answer", "")
            if len(answer) > 2500:
                answer = answer[:2500] + "\n...[truncated]"
            control = row["answerable"] != "true"
            if control:
                version = rx.CONTROL_JUDGE_VERSION
                prompt = rx.fill(ctl, {"language": lang, "question": row["question"],
                                       "reference_answer": row["notes"], "answer": answer})
                source = "none"
            else:
                version = rx.JUDGE_VERSION
                ev_text, source = load_evidence_text(row)
                prompt = rx.fill(tmpl, {"language": lang, "question": row["question"],
                                        "reference_answer": row["reference_answer"], "source": source,
                                        "page_text": ev_text, "answer": answer})

            body = {
                "model": args.judge_model,
                "temperature": 0,
                "max_tokens": 1500,
                "response_format": {"type": "json_object"},
                "messages": [{"role": "user", "content": prompt}],
            }
            rec = {
                "key": f"{a['id']}|{args.judge_model}",
                "id": a["id"],
                "mode": mode,
                "language": lang,
                "judge_model": args.judge_model,
                "prompt_version": version,
                "evidence_source": source,
                "control": control,
                "requested_at": rx.now(),
            }
            ok = False
            key_order = [primary_key] + [k for k in keys if k != primary_key]
            for k in key_order:
                try:
                    resp = call_json_retry(rx.GROQ_URL, body, {"Authorization": f"Bearer {k}"}, args.timeout, 4)
                    text = resp["choices"][0]["message"]["content"]
                    rec["raw_output"] = text
                    rec.update(status="ok", verdict=rx.parse_judge(text))
                    with count_lock:
                        stats["judged"] += 1
                    ok = True
                    break
                except Exception as e:
                    err_s = str(e)
                    rec.update(status="error", error=err_s)
                    if "DAILY_LIMIT" in err_s or "429" in err_s:
                        time.sleep(2.0)
                        continue
                    break
            if not ok:
                with count_lock:
                    stats["errors"] += 1
                print(f"  JUDGE ERROR {a['id']}: {rec.get('error')}", file=sys.stderr, flush=True)
            with write_lock:
                rx.append_jsonl(path, rec)
            time.sleep(max(1.5, args.pause))

    with ThreadPoolExecutor(max_workers=len(keys)) as pool:
        futs = [pool.submit(run_worker, i) for i in range(len(keys))]
        for f in futs:
            f.result()

    print(f"[judge] done ok={stats['judged']} errors={stats['errors']}", flush=True)
    return 0 if stats["errors"] == 0 else 1


def retrieval_scores(cits: list[dict], expected_title: str, k: int) -> dict:
    top = cits[:k]
    rel = [is_relevant(c, expected_title) for c in top]
    first = next((i + 1 for i, x in enumerate(rel) if x), None)
    return {
        "p_at_k": sum(rel) / k,
        "hit": 1.0 if any(rel) else 0.0,
        "rr": 1.0 / first if first else 0.0,
        "n_returned": len(top),
    }


def cmd_metrics(args) -> int:
    rows = load_rows()
    by_id = {lang: {r["id"]: r for r in rows[lang]} for lang in LANGS}

    ret_lookup: dict[tuple[str, str], dict] = {}
    ret_rows = []
    for lang in LANGS:
        for mode in ("B", "C"):
            ans = rx.latest_ok(RAW / f"answers_{mode}_{lang}.jsonl")
            scored = []
            fallback = 0
            for a in ans.values():
                row = by_id[lang][a["id"]]
                gt = gold_title(row, mode)
                if not gt:
                    continue
                resp = a["response"] or {}
                k = resp.get("topK") or 4
                s = retrieval_scores(resp.get("citations") or [], gt, k)
                scored.append(s)
                fallback += 1 if resp.get("crossLingualFallbackUsed") else 0
            if scored:
                n = len(scored)
                hits = int(sum(s["hit"] for s in scored))
                ci = rx.wilson(hits, n)
                p_k = rx.fmt(rx.mean([s["p_at_k"] for s in scored]))
                r_k = rx.fmt(hits / n)
                mrr = rx.fmt(rx.mean([s["rr"] for s in scored]))
                ret_lookup[(mode, lang)] = {"p_at_k": p_k, "r_k": r_k, "mrr": mrr}
                ret_rows.append([lang, mode, n, p_k, r_k, f"{rx.fmt(ci[0])}-{rx.fmt(ci[1])}", mrr,
                                 rx.fmt(rx.mean([s["n_returned"] for s in scored]), 2), fallback])
            else:
                ret_lookup[(mode, lang)] = {"p_at_k": "NOT COMPUTED", "r_k": "NOT COMPUTED", "mrr": "NOT COMPUTED"}

    rx.write_csv(TABLES / "field_survey_retrieval_precision_recall.csv",
                 ["language", "experiment", "n_questions", "precision_at_k", "recall_at_k",
                  "recall_95ci_wilson", "mrr", "mean_chunks_returned", "cross_lingual_fallbacks"], ret_rows)

    q_rows = []
    judged: dict[tuple[str, str], dict[str, dict]] = {}
    q_lookup: dict[tuple[str, str], dict] = {}
    for lang in LANGS:
        for mode in MODES:
            j = {k.split("|")[0]: v for k, v in rx.latest_ok(RAW / f"judge_{mode}_{lang}.jsonl").items()
                 if k.endswith("|" + args.judge_model)}
            judged[(lang, mode)] = j
            ans = [v for v in j.values() if not v["control"]]
            ctl = [v for v in j.values() if v["control"]]
            if not ans:
                continue
            rel = [v["verdict"]["relevance"] for v in ans]
            cor = [v["verdict"]["correctness"] for v in ans]
            hal = sum(1 for v in ans if v["verdict"]["hallucination"])
            abst = sum(1 for v in ans if v["verdict"]["abstained"])
            rci, cci, hci = rx.bootstrap_ci(rel), rx.bootstrap_ci(cor), rx.wilson(hal, len(ans))
            ctl_ok = sum(1 for v in ctl if v["verdict"]["abstained"] and not v["verdict"]["hallucination"])
            row_vals = {
                "n_judged": len(ans),
                "rel": rx.fmt(rx.mean(rel)),
                "rel_ci": f"{rx.fmt(rci[0])}-{rx.fmt(rci[1])}" if rci else "",
                "cor": rx.fmt(rx.mean(cor)),
                "cor_ci": f"{rx.fmt(cci[0])}-{rx.fmt(cci[1])}" if cci else "",
                "hal": rx.fmt(hal / len(ans)),
                "hal_ci": f"{rx.fmt(hci[0])}-{rx.fmt(hci[1])}",
                "abst": rx.fmt(abst / len(ans)),
                "ctl": f"{ctl_ok}/{len(ctl)}" if ctl else "n/a",
            }
            q_lookup[(mode, lang)] = row_vals
            q_rows.append([lang, mode, row_vals["n_judged"], row_vals["rel"], row_vals["rel_ci"],
                           row_vals["cor"], row_vals["cor_ci"], row_vals["hal"], row_vals["hal_ci"],
                           row_vals["abst"], row_vals["ctl"]])

    rx.write_csv(TABLES / "field_survey_answer_quality.csv",
                 ["language", "experiment", "n_answerable_judged", "relevance_mean_1to5", "relevance_95ci_bootstrap",
                  "correctness_mean_1to5", "correctness_95ci_bootstrap", "hallucination_rate",
                  "hallucination_95ci_wilson", "abstention_rate", "controls_correctly_abstained"], q_rows)

    cmp_rows = []
    for lang in LANGS:
        for x, y in (("B", "A"), ("C", "A"), ("C", "B")):
            X, Y = judged[(lang, x)], judged[(lang, y)]
            common = sorted(i for i in set(X) & set(Y) if not X[i]["control"])
            if not common:
                continue
            dc = [X[i]["verdict"]["correctness"] - Y[i]["verdict"]["correctness"] for i in common]
            dr = [X[i]["verdict"]["relevance"] - Y[i]["verdict"]["relevance"] for i in common]
            b = sum(1 for i in common if X[i]["verdict"]["hallucination"] and not Y[i]["verdict"]["hallucination"])
            c = sum(1 for i in common if not X[i]["verdict"]["hallucination"] and Y[i]["verdict"]["hallucination"])
            cmp_rows.append([lang, f"{x} vs {y}", len(common), rx.fmt(rx.mean(dc)), rx.fmt(rx.signflip_p(dc), 4),
                             rx.fmt(rx.mean(dr)), rx.fmt(rx.signflip_p(dr), 4), f"{b}/{c}", rx.fmt(rx.mcnemar_exact_p(b, c), 4)])
    rx.write_csv(TABLES / "field_survey_paired_tests.csv",
                 ["language", "comparison", "n_pairs", "correctness_mean_diff", "correctness_signflip_p",
                  "relevance_mean_diff", "relevance_signflip_p", "hallucination_only_first/only_second",
                  "hallucination_mcnemar_exact_p"], cmp_rows)

    comp_rows = []
    for mode in MODES:
        for lang in LANGS:
            ans_cached = rx.latest_ok(RAW / f"answers_{mode}_{lang}.jsonl")
            tot = sorted((a["response"] or {}).get("totalLatencyMs", 0) for a in ans_cached.values())
            med_ms = tot[len(tot) // 2] if tot else ""
            p95_ms = tot[min(len(tot) - 1, int(0.95 * len(tot)))] if tot else ""
            ret = ret_lookup.get((mode, lang), {})
            ql = q_lookup.get((mode, lang), {})
            comp_rows.append([
                mode, lang, len(ans_cached),
                "n/a (no retrieval)" if mode == "A" else ret.get("p_at_k", ""),
                "n/a (no retrieval)" if mode == "A" else ret.get("r_k", ""),
                "n/a (no retrieval)" if mode == "A" else ret.get("mrr", ""),
                ql.get("n_judged", 0), ql.get("rel", ""), ql.get("rel_ci", ""),
                ql.get("cor", ""), ql.get("cor_ci", ""),
                ql.get("hal", ""), ql.get("hal_ci", ""),
                ql.get("abst", ""), ql.get("ctl", ""),
                med_ms, p95_ms,
            ])

    out_csv = TABLES / "field_survey_experiment_comparison.csv"
    rx.write_csv(out_csv, [
        "experiment", "language", "answers_cached", "precision_at_k", "recall_at_k", "mrr",
        "n_judged", "relevance_mean", "relevance_95ci", "correctness_mean", "correctness_95ci",
        "hallucination_rate", "hallucination_95ci", "abstention_rate", "controls_abstained",
        "latency_median_ms", "latency_p95_ms",
    ], comp_rows)
    print(f"Wrote {out_csv} ({len(comp_rows)} rows)")
    return 0


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("step", choices=["answers", "judge", "metrics"])
    ap.add_argument("--base-url", default="http://localhost:8080")
    ap.add_argument("--email", default="farmer.demo@krishivaani.ai")
    ap.add_argument("--password", default="KrishiDemo@2026")
    ap.add_argument("--langs", nargs="*", choices=LANGS, default=list(LANGS))
    ap.add_argument("--modes", nargs="*", choices=MODES, default=list(MODES))
    ap.add_argument("--limit", type=int, default=0)
    ap.add_argument("--retries", type=int, default=8)
    ap.add_argument("--timeout", type=float, default=120)
    ap.add_argument("--pause", type=float, default=0.5)
    ap.add_argument("--judge-model", default=DEFAULT_JUDGE)
    args = ap.parse_args()
    return {"answers": cmd_answers, "judge": cmd_judge, "metrics": cmd_metrics}[args.step](args)


if __name__ == "__main__":
    sys.exit(main())
