"""Evaluate LLM-generated JUnit 5 suites against the v2 subjects.
评估 v2 实验里每份 LLM 生成的 JUnit 5 测试。

Per suite, in order / 每份测试依次做：
  1. compile as-is; if that fails, try a minimal repair that only adds missing imports
     原样编译；失败则尝试只补 import 的最小修复（结果单独标记）
  2. run on the correct subject -> per-test pass/fail (failing test = wrong oracle)
     在正确代码上运行 → 每个测试的通过/失败（失败 = 断言写错）
  3. re-run twice more -> flaky tests  再跑两次 → 结果不稳定的测试
  4. JaCoCo line / branch coverage  覆盖率
  5. seeded faults (faults/faults.json): a fault is detected when a test that passed on the
     correct code fails on the faulty code  植入缺陷：正确代码上通过、缺陷代码上失败 = 检出
  6. PIT mutation score (STRONGER mutators, failing tests skipped)  变异分数
  7. static test-smell / size metrics (smells.py)  静态 smell 与规模指标

Layout / 目录约定:
    generated/<config>/<Subject>/run<N>/<Subject>Test.java

Usage:
    python scripts/evaluate.py                 # everything under generated/
    python scripts/evaluate.py --only claude-opus
    python scripts/evaluate.py --validate      # run validation/ suites (sanity check of subjects + faults)
"""
import argparse
import csv
import json
import os
import re
import shutil
import subprocess
import xml.etree.ElementTree as ET
from pathlib import Path

import smells

ROOT = Path(__file__).resolve().parent.parent
PROJECT = ROOT / "junit-eval"
PACKAGE = "edu.neu.testgen"
PKG_PATH = Path(*PACKAGE.split("."))
MAIN_DIR = PROJECT / "src" / "main" / "java" / PKG_PATH
TEST_DIR = PROJECT / "src" / "test" / "java" / PKG_PATH
MVNW = str(PROJECT / ("mvnw.cmd" if os.name == "nt" else "mvnw"))
FAULTS = json.loads((ROOT / "faults" / "faults.json").read_text(encoding="utf-8"))

KILLED_STATUSES = {"KILLED", "TIMED_OUT", "MEMORY_ERROR", "RUN_ERROR"}
IGNORED_STATUSES = {"NON_VIABLE"}
FLAKY_RERUNS = 2

FIELDS = [
    "config", "subject", "run", "compiles_as_is", "repaired", "repair_note",
    "tests_total", "tests_passed", "tests_failed", "pass_rate", "flaky_tests",
    "line_cov", "branch_cov",
    "faults_total", "faults_detected", "fault_detection", "faults_detected_ids",
    "mutants_total", "mutants_killed", "mutation_score",
    *smells.FIELDS,
    "notes",
]

# Imports a minimal repair may add, keyed by the simple name javac cannot find.
# 最小修复只允许补这些 import：key 是 javac 报 "cannot find symbol" 的类名
KNOWN_IMPORTS = {
    **{n: f"java.util.{n}" for n in [
        "List", "ArrayList", "LinkedList", "Arrays", "Map", "HashMap", "LinkedHashMap", "Set",
        "HashSet", "Collections", "Optional", "Objects", "Iterator", "Deque", "ArrayDeque"]},
    **{n: f"java.util.function.{n}" for n in [
        "LongSupplier", "Supplier", "BiConsumer", "Consumer", "Function"]},
    **{n: f"java.util.concurrent.atomic.{n}" for n in ["AtomicLong", "AtomicInteger", "AtomicReference"]},
    **{n: f"java.time.{n}" for n in [
        "Clock", "Instant", "LocalDate", "LocalDateTime", "ZoneId", "ZoneOffset", "Duration"]},
    "BigDecimal": "java.math.BigDecimal", "RoundingMode": "java.math.RoundingMode",
    "Stream": "java.util.stream.Stream", "IntStream": "java.util.stream.IntStream",
    "Collectors": "java.util.stream.Collectors",
    **{n: f"org.junit.jupiter.api.{n}" for n in [
        "Test", "BeforeEach", "AfterEach", "BeforeAll", "AfterAll", "Nested", "DisplayName",
        "Disabled", "Timeout", "RepeatedTest", "TestInstance"]},
    **{n: f"org.junit.jupiter.params.provider.{n}" for n in [
        "CsvSource", "ValueSource", "MethodSource", "Arguments", "EnumSource", "NullSource",
        "EmptySource", "NullAndEmptySource"]},
    "ParameterizedTest": "org.junit.jupiter.params.ParameterizedTest",
}


def nested_types(subject: str) -> dict[str, str]:
    """Nested public types of the subject, e.g. BankAccount.Status -> import edu.neu.testgen.BankAccount.Status."""
    src = (MAIN_DIR / f"{subject}.java").read_text(encoding="utf-8")
    names = re.findall(r"public\s+(?:static\s+)?(?:final\s+)?(?:enum|record|class|interface)\s+(\w+)", src)
    return {n: f"{PACKAGE}.{subject}.{n}" for n in names if n != subject}


def mvn(args: list[str], log) -> int:
    proc = subprocess.run([MVNW, "-B", "-o", *args], cwd=PROJECT,
                          stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
                          text=True, encoding="utf-8", errors="replace")
    log.write(f"$ mvnw {' '.join(args)}\n{proc.stdout}\n")
    log.flush()
    return proc.returncode, proc.stdout


def extract_java(text: str, subject: str) -> str:
    """Accept a clean .java file or a pasted chat answer; prefer the code block that declares the test class.
    支持干净的 .java，也支持整段回答；优先取声明了测试类的代码块。"""
    blocks = re.findall(r"```[ \t]*(?:java)?[ \t]*\r?\n(.*?)```", text, re.S)
    for block in blocks:
        if re.search(rf"\bclass\s+{subject}Test\b", block):
            return block
    return blocks[0] if blocks else text


def per_test_outcomes() -> dict[str, bool]:
    """Map 'Class#method[...]' -> passed, from surefire XML reports."""
    outcomes = {}
    for report in (PROJECT / "target" / "surefire-reports").glob("TEST-*.xml"):
        for case in ET.parse(report).getroot().iter("testcase"):
            if case.find("skipped") is not None:
                continue
            key = f"{case.get('classname')}#{case.get('name')}"
            failed = case.find("failure") is not None or case.find("error") is not None
            # Duplicate names (rare) keep the worst outcome
            outcomes[key] = outcomes.get(key, True) and not failed
    return outcomes


def jacoco_coverage(subject: str) -> tuple[float | None, float | None]:
    report = PROJECT / "target" / "site" / "jacoco" / "jacoco.csv"
    if not report.exists():
        return None, None
    lc = lm = bc = bm = 0
    with report.open(encoding="utf-8") as f:
        for row in csv.DictReader(f):
            if row["CLASS"] == subject or row["CLASS"].startswith(subject + "."):
                lc += int(row["LINE_COVERED"]); lm += int(row["LINE_MISSED"])
                bc += int(row["BRANCH_COVERED"]); bm += int(row["BRANCH_MISSED"])
    return (lc / (lc + lm) if lc + lm else None), (bc / (bc + bm) if bc + bm else None)


def pit_mutation(subject: str, log) -> tuple[int | None, int | None]:
    # clean + test-compile first: the seeded-fault step leaves faulty bytecode in target/classes
    # 先 clean 重新编译：植入缺陷那一步会在 target/classes 里留下带缺陷的字节码
    code, _ = mvn(["clean", "test-compile", "org.pitest:pitest-maven:mutationCoverage",
                   f"-DtargetClasses={PACKAGE}.{subject}*",
                   f"-DtargetTests={PACKAGE}.{subject}Test*"], log)
    report = PROJECT / "target" / "pit-reports" / "mutations.csv"
    if code != 0 or not report.exists():
        return None, None
    total = killed = 0
    with report.open(encoding="utf-8") as f:
        for row in csv.reader(f):
            if row[5] in IGNORED_STATUSES:
                continue
            total += 1
            killed += row[5] in KILLED_STATUSES
    return total, killed


def try_repair(source: str, build_output: str, subject: str) -> tuple[str, list[str]]:
    """Add imports for symbols javac could not find. Returns (new source, added imports).
    只补 javac 找不到的类的 import，不做任何其他修改。"""
    missing = set(re.findall(r"symbol:\s+(?:class|variable)\s+(\w+)", build_output))
    candidates = {**KNOWN_IMPORTS, **nested_types(subject)}
    added = [candidates[m] for m in sorted(missing) if m in candidates]
    if not added or len(added) < len(missing):
        return source, []  # something we are not allowed to fix
    lines = "".join(f"import {imp};\n" for imp in added)
    match = re.search(r"^\s*package\s+[\w.]+\s*;\s*\n", source, re.M)
    pos = match.end() if match else 0
    return source[:pos] + lines + source[pos:], added


def write_suite(source: str, subject: str) -> None:
    shutil.rmtree(PROJECT / "src" / "test", ignore_errors=True)
    TEST_DIR.mkdir(parents=True)
    (TEST_DIR / f"{subject}Test.java").write_text(source, encoding="utf-8")


def fmt(x: float | None) -> str:
    return "" if x is None else f"{x:.3f}"


def seeded_fault_detection(subject: str, baseline: dict[str, bool], log) -> tuple[int, list[str]]:
    """Apply each seeded fault in turn; return (#faults, detected ids). Source is always restored.
    逐个打补丁运行；无论成功与否都会还原源码。"""
    src_file = MAIN_DIR / f"{subject}.java"
    original = src_file.read_text(encoding="utf-8")
    faults = [f for f in FAULTS if f["subject"] == subject]
    passing = {k for k, ok in baseline.items() if ok}
    detected = []
    try:
        for fault in faults:
            assert original.count(fault["find"]) == 1, fault["id"]
            src_file.write_text(original.replace(fault["find"], fault["replace"]), encoding="utf-8")
            log.write(f"\n=== seeded fault {fault['id']}: {fault['description']}\n")
            mvn(["test", "-Dmaven.test.failure.ignore=true", "-Djacoco.skip=true"], log)
            outcomes = per_test_outcomes()
            # A passing test that now fails, errors, or disappears (e.g. hangs/crash) detects the fault
            if any(not outcomes.get(k, False) for k in passing):
                detected.append(fault["id"])
    finally:
        src_file.write_text(original, encoding="utf-8")
    return len(faults), detected


def evaluate(test_file: Path, config: str, subject: str, run: str, log) -> dict:
    row = {k: "" for k in FIELDS}
    row.update(config=config, subject=subject, run=run)
    notes = []

    source = extract_java(test_file.read_text(encoding="utf-8"), subject)
    if not re.search(rf"\bclass\s+{subject}Test\b", source):
        notes.append("class name differs from prompt")
    if not re.search(rf"^\s*package\s+{re.escape(PACKAGE)}\s*;", source, re.M):
        notes.append("missing/wrong package")
    row.update(smells.analyze(source))

    write_suite(source, subject)
    code, out = mvn(["clean", "test", "jacoco:report", "-Dmaven.test.failure.ignore=true"], log)
    row["compiles_as_is"] = "yes" if code == 0 else "no"
    row["repaired"] = "no"
    if code != 0:
        fixed, added = try_repair(source, out, subject)
        if not added:
            row["notes"] = "; ".join(notes + ["build failed, not repairable by imports only"])
            return row
        write_suite(fixed, subject)
        code, out = mvn(["clean", "test", "jacoco:report", "-Dmaven.test.failure.ignore=true"], log)
        if code != 0:
            row["notes"] = "; ".join(notes + ["build failed even after import repair"])
            return row
        row.update(repaired="yes", repair_note=" ".join(added))

    baseline = per_test_outcomes()
    total = len(baseline)
    failed = sum(not ok for ok in baseline.values())
    row.update(tests_total=total, tests_passed=total - failed, tests_failed=failed,
               pass_rate=fmt((total - failed) / total if total else None))
    line, branch = jacoco_coverage(subject)
    row.update(line_cov=fmt(line), branch_cov=fmt(branch))

    flaky = set()
    for _ in range(FLAKY_RERUNS):
        mvn(["surefire:test", "-Dmaven.test.failure.ignore=true"], log)
        again = per_test_outcomes()
        flaky |= {k for k in baseline if again.get(k) != baseline[k]}
    row["flaky_tests"] = len(flaky)
    stable = {k: ok and k not in flaky for k, ok in baseline.items()}

    if total - failed == 0:
        notes.append("no passing tests, faults and mutation skipped")
    else:
        n_faults, detected = seeded_fault_detection(subject, stable, log)
        row.update(faults_total=n_faults, faults_detected=len(detected),
                   fault_detection=fmt(len(detected) / n_faults if n_faults else None),
                   faults_detected_ids=" ".join(detected))
        m_total, m_killed = pit_mutation(subject, log)
        if m_total:
            row.update(mutants_total=m_total, mutants_killed=m_killed,
                       mutation_score=fmt(m_killed / m_total))
        else:
            notes.append("PIT failed, see log")

    row["notes"] = "; ".join(notes)
    return row


def collect_inputs(args) -> list[tuple[Path, str, str, str]]:
    if args.validate:
        return [(f, "validation", f.stem.removesuffix("Test"), "ref")
                for f in sorted((ROOT / "validation").glob("*Test.java"))]
    files = sorted(args.generated.glob("*/*/run*/*Test.java"))
    if args.only:
        files = [f for f in files if f.parents[2].name == args.only]
    return [(f, f.parents[2].name, f.parents[1].name, f.parent.name) for f in files]


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--generated", type=Path, default=ROOT / "generated")
    parser.add_argument("--out", type=Path, default=None)
    parser.add_argument("--only", help="evaluate only this config folder")
    parser.add_argument("--validate", action="store_true", help="run the validation/ suites instead")
    parser.add_argument("--new", action="store_true",
                        help="only evaluate suites not yet in the results file, then merge")
    args = parser.parse_args()
    out = args.out or ROOT / "results" / ("validation.csv" if args.validate else "results.csv")

    inputs = collect_inputs(args)
    kept = []
    if args.new and out.exists():
        # Keep earlier rows; skip suites that already have one
        # 保留已有结果，跳过已经评估过的测试
        with out.open(encoding="utf-8") as f:
            kept = list(csv.DictReader(f))
        done = {(r["config"], r["subject"], r["run"]) for r in kept}
        inputs = [i for i in inputs if (i[1], i[2], i[3]) not in done]
        print(f"--new: {len(done)} already evaluated, {len(inputs)} to go")
    if not inputs:
        raise SystemExit("No test files to evaluate")

    log_dir = out.parent / "logs"
    log_dir.mkdir(parents=True, exist_ok=True)
    rows = []
    for f, config, subject, run in inputs:
        print(f"[{config}] {subject} {run} ...", end=" ", flush=True)
        with (log_dir / f"{config}_{subject}_{run}.log").open("w", encoding="utf-8") as log:
            row = evaluate(f, config, subject, run, log)
        rows.append(row)
        print(f"compiles={row['compiles_as_is']}{'(repaired)' if row['repaired'] == 'yes' else ''} "
              f"pass={row['pass_rate']} branch={row['branch_cov']} "
              f"faults={row['faults_detected']}/{row['faults_total']} mut={row['mutation_score']}")

    shutil.rmtree(PROJECT / "src" / "test", ignore_errors=True)
    if args.new:
        rows = sorted(kept + rows, key=lambda r: (r["config"], r["subject"], r["run"]))
    elif args.only and out.exists():
        with out.open(encoding="utf-8") as f:
            kept = [r for r in csv.DictReader(f) if r["config"] != args.only]
        rows = sorted(kept + rows, key=lambda r: (r["config"], r["subject"], r["run"]))
    with out.open("w", newline="", encoding="utf-8") as f:
        writer = csv.DictWriter(f, fieldnames=FIELDS)
        writer.writeheader()
        writer.writerows(rows)
    print(f"\nwrote {out}")


if __name__ == "__main__":
    main()
