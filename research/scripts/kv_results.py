"""Shared helpers for the research notebooks (KV-054, KV-149, KV-154, KV-163/166, KV-164, KV-165).

Loading: every number comes from research/results/raw/*.jsonl (written by run_experiments.py) or
research/results/tables/*.csv. Missing data is reported as NOT COMPUTED, never filled in.

Plotting: static PNG at 300 dpi, light surface. Categorical colours are the first three slots of
the validated reference palette (checked with the dataviz validator, --pairs all, light mode:
worst CVD dE 12.6, normal-vision dE 23.0). Orange and aqua are below 3:1 contrast on white, so
every bar carries a printed value and each figure has its CSV table next to it.
"""
from __future__ import annotations

import math
import os
from pathlib import Path

import run_experiments as rx

ROOT = rx.ROOT
RAW = rx.RAW
TABLES = rx.TABLES
FIGURES = rx.RESULTS / "figures"
NC = rx.NC

SURFACE = "#ffffff"
TEXT = "#191919"
TEXT_2 = "#666666"
GRID = "#e6e6e6"
NEUTRAL = "#9c9c9c"          # reference marks (random baseline) and "Other"
SLOTS = ["#257de0", "#f47230", "#00b894"]   # blue, orange, aqua (fixed order, never cycled)

MODE_COLOR = dict(zip(rx.MODES, SLOTS))      # A blue, B orange, C aqua
LANG_COLOR = dict(zip(rx.LANGS, SLOTS))      # en blue, hi orange, kn aqua
LANG_NAME = {"en": "English", "hi": "Hindi", "kn": "Kannada"}
MODE_LABEL = {"A": "A: LLM only", "B": "B: RAG, English chunks", "C": "C: Multilingual RAG"}


def style():
    import matplotlib as mpl
    mpl.rcParams.update({
        "figure.facecolor": SURFACE, "axes.facecolor": SURFACE, "savefig.facecolor": SURFACE,
        "axes.edgecolor": GRID, "axes.labelcolor": TEXT_2, "axes.titlecolor": TEXT,
        "axes.titlesize": 11, "axes.titleweight": "bold", "axes.labelsize": 9,
        "xtick.color": TEXT_2, "ytick.color": TEXT_2, "xtick.labelsize": 8.5, "ytick.labelsize": 8.5,
        "axes.spines.top": False, "axes.spines.right": False,
        "axes.grid": True, "axes.grid.axis": "y", "grid.color": GRID, "grid.linewidth": 0.6,
        "axes.axisbelow": True, "legend.frameon": False, "legend.fontsize": 8.5,
        "legend.labelcolor": TEXT, "font.size": 9, "savefig.dpi": 300, "savefig.bbox": "tight",
    })


def bar_labels(ax, bars, fmt=None, floors=None):
    """Print each bar's value above it (or above a reference mark at `floors`), in text ink."""
    fmt = fmt or (lambda v: "0" if v == 0 else f"{v:.2f}")
    floors = floors if floors is not None else [0.0] * len(bars)
    for b, floor in zip(bars, floors):
        h = b.get_height()
        if h is None or (isinstance(h, float) and math.isnan(h)):
            continue
        # Lift the label only when a reference mark sits just above the bar and would cover it.
        y = floor if 0 <= floor - h < 0.06 else h
        ax.annotate(fmt(h), (b.get_x() + b.get_width() / 2, y), xytext=(0, 2),
                    textcoords="offset points", ha="center", va="bottom", fontsize=7, color=TEXT)


def title_legend(ax, title, ncol, legend=True, last=None):
    """Title on top, legend directly under it and above the plot area. `last`: label to list last."""
    ax.set_title(title, loc="left", pad=24 if legend else 8)
    if legend:
        handles, labels = ax.get_legend_handles_labels()
        if last in labels:
            i = labels.index(last)
            handles.append(handles.pop(i)); labels.append(labels.pop(i))
        ax.legend(handles, labels, loc="lower left", bbox_to_anchor=(0, 1.0), ncol=ncol, borderaxespad=0.2,
                  handlelength=1.2, columnspacing=1.2)


def save(fig, name: str) -> Path:
    FIGURES.mkdir(parents=True, exist_ok=True)
    path = FIGURES / name
    fig.savefig(path, dpi=300)
    return path


def remove_stale(name: str) -> None:
    """A figure that cannot be drawn from current data must not survive from an older run."""
    p = FIGURES / name
    if p.exists():
        p.unlink()


def note(fig, text: str) -> None:
    """Source/method note under everything already drawn (axis labels included)."""
    fig.canvas.draw()
    r = fig.canvas.get_renderer()
    inv = fig.transFigure.inverted()
    y0 = min(ax.get_tightbbox(r).transformed(inv).y0 for ax in fig.axes)
    fig.text(0.0, y0 - 0.01, text, ha="left", va="top", fontsize=7, color=TEXT_2, wrap=True)


def answers(mode: str, lang: str) -> dict[str, dict]:
    return rx.latest_ok(RAW / f"answers_{mode}_{lang}.jsonl")


def verdicts(mode: str, lang: str, judge_model: str | None = None) -> dict[str, dict]:
    judge_model = judge_model or os.environ.get("KV_JUDGE_MODEL", "openai/gpt-oss-120b")
    return {k.split("|")[0]: v for k, v in rx.latest_ok(RAW / f"judge_{mode}_{lang}.jsonl").items()
            if k.endswith("|" + judge_model)}


def holm(pvalues: list[float]) -> list[float]:
    """Holm-Bonferroni adjusted p-values, in the input order."""
    m = len(pvalues)
    order = sorted(range(m), key=lambda i: pvalues[i])
    adj = [0.0] * m
    running = 0.0
    for rank, i in enumerate(order):
        running = max(running, min(1.0, (m - rank) * pvalues[i]))
        adj[i] = running
    return adj


# ----------------------------------------------------------------------------- metrics from raw cache

def _ci(pair):
    return None if pair is None else f"{pair[0]:.3f}-{pair[1]:.3f}"


def experiment_metrics(mode: str, judge_model: str | None = None) -> list[dict]:
    judge_model = judge_model or os.environ.get("KV_JUDGE_MODEL", "openai/gpt-oss-120b")
    """One row per language for one experiment. Missing parts say NOT COMPUTED with the reason."""
    rows = rx.load_rows()
    by_id = {lang: {r["id"]: r for r in rows[lang]} for lang in rx.LANGS}
    out = []
    for lang in rx.LANGS:
        ans = answers(mode, lang)
        row = {"experiment": mode, "language": lang, "answers_cached": len(ans)}
        # retrieval (B, C only)
        if mode == "A":
            for k in ("precision_at_k", "recall_at_k", "mrr"):
                row[k] = "n/a (no retrieval)"
        else:
            sc = []
            for a in ans.values():
                g = rx.gold(by_id[lang][a["id"]])
                if g:
                    resp = a["response"] or {}
                    sc.append(rx.retrieval_scores(resp.get("citations") or [], g, resp.get("topK") or 4))
            if sc:
                row["precision_at_k"] = round(rx.mean([s["p_at_k"] for s in sc]), 3)
                row["recall_at_k"] = round(rx.mean([s["hit"] for s in sc]), 3)
                row["mrr"] = round(rx.mean([s["rr"] for s in sc]), 3)
            else:
                for k in ("precision_at_k", "recall_at_k", "mrr"):
                    row[k] = f"{NC}: no cached {mode} answers for {lang}"
        # judged quality
        j = verdicts(mode, lang, judge_model)
        qa = [v["verdict"] for v in j.values() if not v["control"]]
        ctl = [v["verdict"] for v in j.values() if v["control"]]
        row["n_judged"] = len(qa)
        if qa:
            rel = [v["relevance"] for v in qa]
            cor = [v["correctness"] for v in qa]
            hal = sum(v["hallucination"] for v in qa)
            row.update(relevance_mean=round(rx.mean(rel), 3), relevance_95ci=_ci(rx.bootstrap_ci(rel)),
                       correctness_mean=round(rx.mean(cor), 3), correctness_95ci=_ci(rx.bootstrap_ci(cor)),
                       hallucination_rate=round(hal / len(qa), 3), hallucination_95ci=_ci(rx.wilson(hal, len(qa))),
                       abstention_rate=round(sum(v["abstained"] for v in qa) / len(qa), 3),
                       controls_abstained=(f"{sum(v['abstained'] and not v['hallucination'] for v in ctl)}/{len(ctl)}"
                                           if ctl else "n/a"))
        else:
            reason = f"{NC}: no judge verdicts for {mode}/{lang}"
            for k in ("relevance_mean", "relevance_95ci", "correctness_mean", "correctness_95ci",
                      "hallucination_rate", "hallucination_95ci", "abstention_rate", "controls_abstained"):
                row[k] = reason
        lat = sorted((a["response"] or {}).get("totalLatencyMs", 0) for a in ans.values())
        row["latency_median_ms"] = lat[len(lat) // 2] if lat else f"{NC}: no cached answers"
        row["latency_p95_ms"] = lat[min(len(lat) - 1, int(0.95 * len(lat)))] if lat else f"{NC}: no cached answers"
        out.append(row)
    return out


def paired_tests(judge_model: str | None = None) -> list[dict]:
    judge_model = judge_model or os.environ.get("KV_JUDGE_MODEL", "openai/gpt-oss-120b")
    """B vs A, C vs A, C vs B per language on the same answerable questions, with Holm-adjusted p."""
    out = []
    for lang in rx.LANGS:
        for x, y in (("B", "A"), ("C", "A"), ("C", "B")):
            X, Y = verdicts(x, lang, judge_model), verdicts(y, lang, judge_model)
            ids = sorted(i for i in set(X) & set(Y) if not X[i]["control"])
            row = {"language": lang, "comparison": f"{x} vs {y}", "n_pairs": len(ids)}
            if not ids:
                row["status"] = f"{NC}: no paired judge verdicts"
                out.append(row)
                continue
            dc = [X[i]["verdict"]["correctness"] - Y[i]["verdict"]["correctness"] for i in ids]
            dr = [X[i]["verdict"]["relevance"] - Y[i]["verdict"]["relevance"] for i in ids]
            b = sum(X[i]["verdict"]["hallucination"] and not Y[i]["verdict"]["hallucination"] for i in ids)
            c = sum(Y[i]["verdict"]["hallucination"] and not X[i]["verdict"]["hallucination"] for i in ids)
            row.update(status="computed", correctness_diff=rx.mean(dc), correctness_p=rx.signflip_p(dc),
                       relevance_diff=rx.mean(dr), relevance_p=rx.signflip_p(dr),
                       halluc_only_first=b, halluc_only_second=c, hallucination_p=rx.mcnemar_exact_p(b, c))
            out.append(row)
    done = [r for r in out if r["status"] == "computed"]
    for metric in ("correctness_p", "relevance_p", "hallucination_p"):
        adj = holm([r[metric] for r in done])
        for r, a in zip(done, adj):
            r[metric + "_holm"] = a
    return out
