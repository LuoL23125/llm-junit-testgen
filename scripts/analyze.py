"""Summarize results.csv into tables, statistics and figures for the final deck.
把 results.csv 汇总成表格、统计检验和图。

Two views of every metric (DESIGN.md §6.3):
  as-is     a suite that does not compile scores 0 on every quality metric
  repaired  import-repaired suites are scored normally; unrepairable ones are dropped
两种口径：as-is（编译失败按 0 分）和 repaired（只补 import 后正常计分）。

Usage:
    python scripts/analyze.py [--results results/results.csv] [--out results/analysis]
Outputs: summary.md, summary.csv, stats.md, fig_*.png
"""
import argparse
import csv
import json
import re
import statistics as st
from itertools import combinations
from pathlib import Path

from scipy import stats

import vizstyle as vs
from vizstyle import plt

ROOT = Path(__file__).resolve().parent.parent
CONFIGS = json.loads((ROOT / "configs.json").read_text(encoding="utf-8"))
ORDER = [c["id"] for c in CONFIGS["configs"] + CONFIGS.get("optional_configs", [])]
EQ1 = ["chatgpt", "gemini", "llama", "deepseek", "claude-sonnet"]
EQ2 = ["claude-haiku", "claude-sonnet", "claude-opus"]
EQ3 = [("claude-opus", "claude-opus-high"), ("deepseek", "deepseek-think")]  # (less, more thinking)
METRICS = [  # (column, label, higher is better)
    ("pass_rate", "Pass rate on correct code", True),
    ("branch_cov", "Branch coverage", True),
    ("mutation_score", "Mutation score", True),
    ("fault_detection", "Seeded-fault detection", True),
    ("smelly_test_ratio", "Share of tests with smells", False),
]


def load(path: Path) -> list[dict]:
    with path.open(encoding="utf-8") as f:
        return list(csv.DictReader(f))


def value(row: dict, col: str, view: str) -> float | None:
    """Metric value under a view; None means 'drop this observation'."""
    compiled = row["compiles_as_is"] == "yes"
    usable = compiled or row["repaired"] == "yes"
    if col == "smelly_test_ratio":  # static metric, defined even without compiling
        return float(row[col]) if row[col] else None
    if view == "as-is" and not compiled:
        return 0.0
    if not usable:
        return None
    return float(row[col]) if row[col] else 0.0  # e.g. no passing tests -> mutation skipped -> 0


def a12(x: list[float], y: list[float]) -> float:
    """Vargha-Delaney A12: probability that a value from x beats one from y (ties count half)."""
    wins = sum((a > b) + 0.5 * (a == b) for a in x for b in y)
    return wins / (len(x) * len(y))


def magnitude(a: float) -> str:
    d = abs(a - 0.5)
    return "negligible" if d < 0.06 else "small" if d < 0.14 else "medium" if d < 0.21 else "large"


def holm(pvals: list[float]) -> list[float]:
    order = sorted(range(len(pvals)), key=lambda i: pvals[i])
    adjusted, running = [0.0] * len(pvals), 0.0
    for rank, i in enumerate(order):
        running = max(running, min(1.0, (len(pvals) - rank) * pvals[i]))
        adjusted[i] = running
    return adjusted


def by_config(rows, col, view) -> dict[str, list[float]]:
    out = {}
    for r in rows:
        v = value(r, col, view)
        if v is not None:
            out.setdefault(r["config"], []).append(v)
    return out


def subject_means(rows, col, view, config) -> dict[str, float]:
    per = {}
    for r in rows:
        if r["config"] == config:
            v = value(r, col, view)
            if v is not None:
                per.setdefault(r["subject"], []).append(v)
    return {s: st.mean(v) for s, v in per.items()}


def fmt_med(vals: list[float]) -> str:
    if not vals:
        return "–"
    q = st.quantiles(vals, n=4, method="inclusive") if len(vals) > 1 else [vals[0]] * 3
    return f"{st.median(vals):.2f} [{q[0]:.2f}–{q[2]:.2f}]"


def summary(rows, configs, out: Path) -> None:
    lines = ["# Summary (median [IQR]) per configuration", ""]
    table_rows = []
    for view in ("as-is", "repaired"):
        lines += [f"## View: {view}", "",
                  "| Config | n | Compile (as-is) | Repaired | " + " | ".join(m[1] for m in METRICS) + " |",
                  "|---" * (4 + len(METRICS)) + "|"]
        for c in configs:
            rs = [r for r in rows if r["config"] == c]
            comp = sum(r["compiles_as_is"] == "yes" for r in rs)
            rep = sum(r["repaired"] == "yes" for r in rs)
            cells = [fmt_med(by_config(rs, m[0], view).get(c, [])) for m in METRICS]
            lines.append(f"| {c} | {len(rs)} | {comp}/{len(rs)} | {rep} | " + " | ".join(cells) + " |")
            table_rows.append({"view": view, "config": c, "n": len(rs), "compiled_as_is": comp, "repaired": rep,
                               **{m[0]: cells[i] for i, m in enumerate(METRICS)}})
        lines.append("")
    # Stability: mean over subjects of the standard deviation across runs
    lines += ["## Stability (mean SD across the 3 runs, repaired view)", "",
              "| Config | " + " | ".join(m[1] for m in METRICS) + " |", "|---" * (1 + len(METRICS)) + "|"]
    for c in configs:
        cells = []
        for col, _, _ in METRICS:
            per = {}
            for r in rows:
                if r["config"] == c and (v := value(r, col, "repaired")) is not None:
                    per.setdefault(r["subject"], []).append(v)
            sds = [st.stdev(v) for v in per.values() if len(v) > 1]
            cells.append(f"{st.mean(sds):.3f}" if sds else "–")
        lines.append(f"| {c} | " + " | ".join(cells) + " |")
    (out / "summary.md").write_text("\n".join(lines) + "\n", encoding="utf-8")
    with (out / "summary.csv").open("w", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=list(table_rows[0]))
        w.writeheader()
        w.writerows(table_rows)


def statistics_report(rows, out: Path) -> None:
    present = {r["config"] for r in rows}
    lines = ["# Statistics", "", "Friedman blocks = subjects (runs averaged). Pairwise: Wilcoxon signed-rank on subject means, Holm-adjusted. "
             "Effect size: Vargha-Delaney Â12 on all observations (>0.5 = first config better on a higher-is-better metric).", ""]
    for view in ("as-is", "repaired"):
        lines += [f"## View: {view}", ""]
        eq1 = [c for c in EQ1 if c in present]
        for col, label, _ in METRICS:
            means = {c: subject_means(rows, col, view, c) for c in eq1}
            subjects = sorted(set.intersection(*(set(m) for m in means.values()))) if means else []
            lines.append(f"### EQ1 · {label}")
            if len(eq1) >= 3 and len(subjects) >= 2:
                data = [[means[c][s] for s in subjects] for c in eq1]
                try:
                    chi, p = stats.friedmanchisquare(*data)
                    lines.append(f"Friedman χ² = {chi:.2f}, p = {p:.4f} (k = {len(eq1)}, blocks = {len(subjects)})")
                except ValueError as e:
                    lines.append(f"Friedman not computable: {e}")
                pairs = list(combinations(eq1, 2))
                raw = []
                for a, b in pairs:
                    x, y = [means[a][s] for s in subjects], [means[b][s] for s in subjects]
                    try:
                        raw.append(stats.wilcoxon(x, y).pvalue if any(i != j for i, j in zip(x, y)) else 1.0)
                    except ValueError:
                        raw.append(1.0)
                adj = holm(raw)
                obs = by_config(rows, col, view)
                lines += ["", "| Pair | Â12 | magnitude | p (Holm) |", "|---|---|---|---|"]
                for (a, b), p_adj in zip(pairs, adj):
                    e = a12(obs.get(a, []), obs.get(b, [])) if obs.get(a) and obs.get(b) else float("nan")
                    lines.append(f"| {a} vs {b} | {e:.2f} | {magnitude(e)} | {p_adj:.3f} |")
            lines.append("")
        lines.append("### EQ2 · Claude tier ladder (adjacent Â12)")
        lines += ["", "| Metric | Haiku→Sonnet Â12 | Sonnet→Opus Â12 | Haiku→Opus Â12 |", "|---|---|---|---|"]
        for col, label, _ in METRICS:
            obs = by_config(rows, col, view)
            if all(c in obs for c in EQ2):
                h, s_, o = (obs[c] for c in EQ2)
                lines.append(f"| {label} | {a12(s_, h):.2f} | {a12(o, s_):.2f} | {a12(o, h):.2f} |")
        lines.append("")
        lines.append("### EQ3 · Thinking on vs off (Â12 = P(thinking beats no thinking))")
        lines += ["", "| Pair | Metric | Â12 | magnitude | Wilcoxon p (subject means) |", "|---|---|---|---|---|"]
        for off, on in EQ3:
            if off not in present or on not in present:
                continue
            for col, label, _ in METRICS:
                obs = by_config(rows, col, view)
                mo, mn = subject_means(rows, col, view, off), subject_means(rows, col, view, on)
                subj = sorted(set(mo) & set(mn))
                x, y = [mn[s] for s in subj], [mo[s] for s in subj]
                try:
                    p = stats.wilcoxon(x, y).pvalue if any(i != j for i, j in zip(x, y)) else 1.0
                except ValueError:
                    p = float("nan")
                e = a12(obs.get(on, []), obs.get(off, []))
                lines.append(f"| {on} vs {off} | {label} | {e:.2f} | {magnitude(e)} | {p:.3f} |")
        lines.append("")
    (out / "stats.md").write_text("\n".join(lines) + "\n", encoding="utf-8")


def strip_figure(rows, configs, col, label, view, out: Path) -> None:
    """One dot per suite + median tick; Claude family in orange, other vendors in blue."""
    obs = by_config(rows, col, view)
    configs = [c for c in configs if c in obs]
    fig, ax = plt.subplots(figsize=(10, 4.4))
    for i, c in enumerate(configs):
        vals = sorted(obs[c])
        color = vs.ORANGE if c.startswith("claude") else vs.BLUE
        xs = [i + (j - (len(vals) - 1) / 2) * min(0.035, 0.6 / max(len(vals), 1)) for j in range(len(vals))]
        ax.scatter(xs, vals, s=34, color=color, edgecolor=vs.SURFACE, linewidth=1.5, zorder=3)
        med = st.median(vals)
        ax.plot([i - 0.32, i + 0.32], [med, med], color=vs.INK, linewidth=2, zorder=4)
    ax.set_xticks(range(len(configs)), configs, rotation=20, ha="right")
    ax.set_ylim(-0.03, 1.05)
    ax.yaxis.set_major_formatter(plt.FuncFormatter(lambda v, _: f"{v:.0%}"))
    ax.grid(axis="x", visible=False)
    ax.scatter([], [], color=vs.BLUE, label="other vendors")
    ax.scatter([], [], color=vs.ORANGE, label="Claude family")
    ax.plot([], [], color=vs.INK, linewidth=2, label="median")
    ax.legend(loc="lower right", bbox_to_anchor=(1.0, 1.0), ncol=3, fontsize=10)
    fig.suptitle(f"{label} ({view})", x=0.02, ha="left", fontsize=14, fontweight="semibold")
    vs.save(fig, out / f"fig_{col}_{view}.png")


def think_seconds(notes: str) -> float | None:
    """Parse 'Thought for 1m 43s' / 'thought 16s' / 'Thought for 9 seconds' -> seconds.
    从 notes 里解析思考时长（秒）；写法不统一，这里统一处理。"""
    m = re.search(r"(?:(\d+)\s*m(?:in)?\s*)?(\d+)\s*s(?:ec(?:ond)?s?)?\b", notes or "", re.I)
    if not m:
        m2 = re.search(r"(\d+)\s*m(?:in)?\b", notes or "", re.I)
        return float(m2.group(1)) * 60 if m2 else None
    return float(m.group(1) or 0) * 60 + float(m.group(2))


def med(vals: list[float]) -> float | None:
    return st.median(vals) if vals else None


def export_json(rows: list[dict], out: Path) -> None:
    """Key numbers for the deck generator (repaired view unless stated).
    给 deck 生成脚本用的关键数字（默认 repaired 口径）。"""
    log_path = ROOT / "collection_log.csv"
    log = {}
    if log_path.exists():
        for r in load(log_path):
            if not r["notes"].startswith("INVALIDATED"):
                log[(r["config"], r["subject"], f"run{r['run']}")] = r
    for r in rows:
        meta = log.get((r["config"], r["subject"], r["run"]), {})
        r["_thinking"] = meta.get("thinking_observed", "")
        r["_think_s"] = think_seconds(meta.get("notes", ""))
        r["_chars"] = int(meta["chars"]) if meta.get("chars") else None

    faults = json.loads((ROOT / "faults" / "faults.json").read_text(encoding="utf-8"))
    runs = sorted({r["run"] for r in rows})
    data = {"n_suites": len(rows), "runs": runs, "configs": {}, "faults": [], "eq3": [], "sensitivity": {}}

    for c in [c for c in ORDER if any(r["config"] == c for r in rows)]:
        rs = [r for r in rows if r["config"] == c]
        usable = [r for r in rs if r["pass_rate"]]
        vals = lambda col, view="repaired": [v for r in rs if (v := value(r, col, view)) is not None]
        # Stability: same config + subject across runs -> mean absolute difference
        # 稳定性：同一配置、同一个类在不同 run 之间的平均绝对差
        stab = {}
        for col in ("pass_rate", "mutation_score", "fault_detection"):
            diffs = []
            for s in {r["subject"] for r in rs}:
                v = [value(r, col, "repaired") for r in rs if r["subject"] == s]
                v = [x for x in v if x is not None]
                if len(v) >= 2:
                    diffs.append(max(v) - min(v))
            stab[col] = round(st.mean(diffs), 3) if diffs else None
        data["configs"][c] = {
            "n": len(rs),
            "compiled_as_is": sum(r["compiles_as_is"] == "yes" for r in rs),
            "repaired": sum(r["repaired"] == "yes" for r in rs),
            "zero_wrong_oracle": sum(r["pass_rate"] == "1.000" for r in rs),
            "wrong_assertions_total": sum(int(r["tests_failed"] or 0) for r in rs),
            "pass_rate_median": med(vals("pass_rate")),
            "pass_rate_mean": round(st.mean(vals("pass_rate")), 3) if vals("pass_rate") else None,
            "faults_detected": sum(int(r["faults_detected"] or 0) for r in rs),
            "faults_total": 3 * len(rs),
            "mutation_median": med(vals("mutation_score")),
            "mutation_asis_median": med(vals("mutation_score", "as-is")),
            "branch_median": med(vals("branch_cov")),
            "line_median": med(vals("line_cov")),
            "smelly_median": med(vals("smelly_test_ratio")),
            "tests_median": med([int(r["tests_total"]) for r in usable]),
            "chars_median": med([r["_chars"] for r in rs if r["_chars"]]),
            "thinking": {k: sum(r["_thinking"] == k for r in rs) for k in ("no", "auto", "yes")},
            "think_seconds_median": med([r["_think_s"] for r in rs if r["_think_s"] is not None]),
            "stability_range": stab,
        }

    for f in faults:
        rs = [r for r in rows if r["subject"] == f["subject"] and r["faults_total"]]
        hit = [r for r in rs if f["id"] in r["faults_detected_ids"].split()]
        data["faults"].append({"id": f["id"], "subject": f["subject"], "description": f["description"],
                               "detected": len(hit), "total": len(rs),
                               "missed_by": sorted({r["config"] for r in rs if r not in hit})})

    for less, more in EQ3:
        if less not in data["configs"] or more not in data["configs"]:
            continue
        pair = {"less": less, "more": more, "metrics": {}}
        for col in ("pass_rate", "mutation_score", "fault_detection", "smelly_test_ratio"):
            a, b = by_config(rows, col, "repaired").get(more, []), by_config(rows, col, "repaired").get(less, [])
            pair["metrics"][col] = {"more_median": med(a), "less_median": med(b),
                                    "a12_more_vs_less": round(a12(a, b), 3) if a and b else None}
        data["eq3"].append(pair)

    # EQ1 sensitivity: drop suites where the product thought on its own
    # EQ1 敏感性：去掉网页"自动思考"的样本再算一次
    no_auto = [r for r in rows if r["_thinking"] != "auto"]
    for c in EQ1:
        a = by_config(no_auto, "fault_detection", "repaired").get(c, [])
        p_ = by_config(no_auto, "pass_rate", "repaired").get(c, [])
        data["sensitivity"][c] = {"n_without_auto": len(a), "fault_detection_median": med(a), "pass_rate_median": med(p_)}

    # Per-run breakdown and totals (professor 10/12: show run 1, run 2 and combined; give denominators)
    # 分轮统计与总数（教授 10/12：分别显示 run 1、run 2 和合计，所有数字带分母）
    from evaluate import extract_java
    import org_metrics
    data["per_run"] = {}
    data["organization"] = {}
    for c in data["configs"]:
        rs = [r for r in rows if r["config"] == c]
        data["configs"][c]["tests_total"] = sum(int(r["tests_total"] or 0) for r in rs)
        data["configs"][c]["assertions_total"] = sum(int(r["assertions"] or 0) for r in rs)
        data["configs"][c]["suites_with_failing_test"] = sum(bool(r["pass_rate"]) and r["pass_rate"] != "1.000" for r in rs)
        per = {}
        for run in runs:
            rr = [r for r in rs if r["run"] == run]
            per[run] = {
                "suites": len(rr),
                "compiled": sum(r["compiles_as_is"] == "yes" or r["repaired"] == "yes" for r in rr),
                "tests": sum(int(r["tests_total"] or 0) for r in rr),
                "failing_tests": sum(int(r["tests_failed"] or 0) for r in rr),
                "suites_with_failing_test": sum(bool(r["pass_rate"]) and r["pass_rate"] != "1.000" for r in rr),
                "faults_detected": sum(int(r["faults_detected"] or 0) for r in rr),
                "faults_total": 3 * len(rr),
            }
        data["per_run"][c] = per
        org = []
        for r in rs:
            f = ROOT / "generated" / c / r["subject"] / r["run"] / f"{r['subject']}Test.java"
            if f.exists():
                org.append(org_metrics.analyze(extract_java(f.read_text(encoding="utf-8"), r["subject"])))
        org = [o for o in org if o.get("tests")]
        if org:
            data["organization"][c] = {
                "suites": len(org),
                "suites_with_nested": sum(o["nested_groups"] > 0 for o in org),
                "display_name_ratio": round(st.mean(o["display_name_ratio"] for o in org), 3),
                "parameterized_ratio": round(st.mean(o["parameterized_ratio"] for o in org), 3),
                "duplicate_tests": sum(o["duplicate_tests"] for o in org),
                "no_assert_tests": sum(o["no_assert_tests"] for o in org),
                "generic_names": sum(o["generic_names"] for o in org),
                "name_words_median": st.median(o["name_words_median"] for o in org),
            }
    data["mutants_per_subject"] = {s: med([int(r["mutants_total"]) for r in rows if r["subject"] == s and r["mutants_total"]])
                                   for s in sorted({r["subject"] for r in rows})}
    (out / "summary.json").write_text(json.dumps(data, indent=2), encoding="utf-8")


def main() -> None:
    p = argparse.ArgumentParser()
    p.add_argument("--results", type=Path, default=ROOT / "results" / "results.csv")
    p.add_argument("--out", type=Path, default=ROOT / "results" / "analysis")
    args = p.parse_args()
    rows = load(args.results)
    args.out.mkdir(parents=True, exist_ok=True)
    configs = [c for c in ORDER if any(r["config"] == c for r in rows)]
    summary(rows, configs, args.out)
    statistics_report(rows, args.out)
    export_json(rows, args.out)
    vs.setup()
    for col, label, _ in METRICS:
        for view in ("as-is", "repaired"):
            if col == "smelly_test_ratio" and view == "as-is":
                continue
            strip_figure(rows, configs, col, label, view, args.out)
    print(f"wrote {args.out}")


if __name__ == "__main__":
    main()
