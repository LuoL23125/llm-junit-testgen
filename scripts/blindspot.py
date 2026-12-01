"""Blind-spot analysis in the spirit of BlindSpotEval (Shi et al., 2026): which kinds of input does
each generated suite actually pass to the class under test?
仿照 BlindSpotEval（Shi et al., 2026）的盲点分析：每份生成的测试实际给被测类传了哪些类别的输入？

Method / 方法:
  1. Copy junit-eval/ to a scratch project and insert one logging call at the start of every public
     method that takes arguments (Probe.log). The logging does not change behavior.
     复制 junit-eval/，在每个带参数的 public 方法开头插一行 Probe.log 记录实参，不改变行为。
  2. Run each generated suite on the instrumented classes; collect the distinct argument tuples.
     在插桩后的类上运行每份测试，收集所有不同的实参组合。
  3. Check per-class obligations in four categories, derived from the Javadoc:
     NULL, NEGATIVE, ZERO/EMPTY, BOUNDARY (documented thresholds, on both sides).
     按 Javadoc 定义四类义务：NULL、负数、零 / 空值、边界值（写明的阈值两侧）。

Usage:
    python scripts/blindspot.py run   [--generated generated] [--out results/blindspot]   # slow: one mvn run per suite
    python scripts/blindspot.py score [--out results/blindspot]                           # obligations -> CSV + summary
"""
import argparse
import csv
import json
import os
import re
import shutil
import subprocess
import sys
from decimal import Decimal
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from evaluate import extract_java  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
SRC_PROJECT = ROOT / "junit-eval"
PKG = Path("src/main/java/edu/neu/testgen")
TEST_PKG = Path("src/test/java/edu/neu/testgen")

PROBE_JAVA = r'''package edu.neu.testgen;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** Records the distinct argument tuples passed to public methods (blind-spot analysis only). */
public final class Probe {
    private static final Set<String> SEEN = new LinkedHashSet<>();
    static {
        Runtime.getRuntime().addShutdownHook(new Thread(Probe::flush));
    }
    private Probe() { }

    public static synchronized void log(String method, Object... args) {
        StringBuilder sb = new StringBuilder("[").append(str(method));
        for (Object a : args) {
            sb.append(',').append(enc(a));
        }
        SEEN.add(sb.append(']').toString());
    }

    /** "null", "nullkey", "nullvalue" or "ok" (Map.of() rejects containsKey(null), so iterate). */
    public static String describeMap(Map<?, ?> m) {
        if (m == null) return null;
        for (Map.Entry<?, ?> e : m.entrySet()) {
            if (e.getKey() == null) return "nullkey";
            if (e.getValue() == null) return "nullvalue";
        }
        return "ok";
    }

    private static String enc(Object a) {
        if (a == null) return "null";
        if (a instanceof BigDecimal) return ((BigDecimal) a).toPlainString();
        if (a instanceof Number || a instanceof Boolean) return a.toString();
        if (a instanceof String) return str((String) a);
        if (a instanceof Enum) return str(((Enum<?>) a).name());
        return "{\"obj\":" + str(a.getClass().getSimpleName()) + "}";
    }

    private static String str(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20 || c > 0x7e) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
            }
        }
        return sb.append('"').toString();
    }

    private static synchronized void flush() {
        String out = System.getenv("PROBE_OUT");
        if (out == null) return;
        try {
            Files.write(Paths.get(out), SEEN, StandardCharsets.UTF_8,
                    java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}
'''

# (class file, unique anchor line ending with '{', statement inserted right after it)
# （类文件，唯一的锚点行，插在其后的语句）
PROBES = [
    ("ShippingCostCalculator", "BigDecimal orderSubtotal, String promoCode) {",
     'Probe.log("quote", weightKg, zone, express, orderSubtotal, promoCode);'),
    ("TextWrapper", "public static List<String> wrap(String text, int width) {", 'Probe.log("wrap", text, width);'),
    ("TextWrapper", "public static List<String> justify(String text, int width) {", 'Probe.log("justify", text, width);'),
    ("TextWrapper", "public static String truncate(String s, int maxLength, String ellipsis) {",
     'Probe.log("truncate", s, maxLength, ellipsis);'),
    ("TokenBucketRateLimiter", "LongSupplier clock) {",
     'Probe.log("ctor", capacity, refillTokens, refillPeriodNanos, clock);'),
    ("TokenBucketRateLimiter", "public boolean tryAcquire(long permits) {", 'Probe.log("tryAcquire", permits, this.capacity);'),
    ("TokenBucketRateLimiter", "public long nanosUntilAvailable(long permits) {",
     'Probe.log("nanosUntilAvailable", permits, this.capacity);'),
    ("BankAccount", "public BankAccount(String id, long overdraftLimitCents, Clock clock) {",
     'Probe.log("ctor", id, overdraftLimitCents, clock);'),
    ("BankAccount", "public void deposit(long cents) {", 'Probe.log("deposit", cents);'),
    ("BankAccount", "public void withdraw(long cents) {", 'Probe.log("withdraw", cents);'),
    ("BankAccount", "public void transferTo(BankAccount target, long cents) {", 'Probe.log("transferTo", target, cents);'),
    ("LruCache", "public LruCache(int capacity, BiConsumer<K, V> evictionListener) {", 'Probe.log("ctor", capacity);'),
    ("LruCache", "public V get(K key) {", 'Probe.log("get", key);'),
    ("LruCache", "public V peek(K key) {", 'Probe.log("peek", key);'),
    ("LruCache", "public boolean containsKey(K key) {", 'Probe.log("containsKey", key);'),
    ("LruCache", "public V put(K key, V value) {", 'Probe.log("put", key, value);'),
    ("LruCache", "public V remove(K key) {", 'Probe.log("remove", key);'),
    ("LruCache", "public void resize(int newCapacity) {", 'Probe.log("resize", newCapacity, index.size());'),
    ("ExpressionEvaluator", "public ExpressionEvaluator(Map<String, Long> variables) {",
     'Probe.log("ctor", Probe.describeMap(variables));'),
    ("ExpressionEvaluator", "public long evaluate(String expression) {", 'Probe.log("evaluate", expression);'),
]


def mvnw(project: Path) -> str:
    return str(project / ("mvnw.cmd" if os.name == "nt" else "mvnw"))


def build_project(work: Path) -> None:
    if work.exists():
        shutil.rmtree(work)
    shutil.copytree(SRC_PROJECT, work, ignore=shutil.ignore_patterns("target"))
    (work / TEST_PKG).mkdir(parents=True, exist_ok=True)
    for f in (work / TEST_PKG).glob("*.java"):
        f.unlink()
    (work / PKG / "Probe.java").write_text(PROBE_JAVA, encoding="utf-8")
    for cls, anchor, stmt in PROBES:
        p = work / PKG / f"{cls}.java"
        s = p.read_text(encoding="utf-8")
        assert s.count(anchor) == 1, (cls, anchor)
        i = s.index(anchor) + len(anchor)
        s = s[:i] + "\n        " + stmt + s[i:]
        p.write_text(s, encoding="utf-8")


def cmd_run(args) -> None:
    out = args.out
    (out / "args").mkdir(parents=True, exist_ok=True)
    work = Path(os.environ.get("TEMP", "/tmp")) / "blindspot_proj"
    build_project(work)
    suites = sorted(args.generated.glob("*/*/run*/*Test.java"))
    status = []
    for k, f in enumerate(suites, 1):
        config, subject, run = f.parents[2].name, f.parents[1].name, f.parent.name
        dest = out / "args" / f"{config}__{subject}__{run}.jsonl"
        if dest.exists() and not args.force:
            continue
        for old in (work / TEST_PKG).glob("*.java"):
            old.unlink()
        # Same extraction as evaluate.py (raw answers may be wrapped in a ```java fence)
        # 与 evaluate.py 相同的提取：原始回答可能包着 ```java 代码块
        (work / TEST_PKG / f.name).write_text(extract_java(f.read_text(encoding="utf-8"), subject), encoding="utf-8")
        tmp = dest.with_suffix(".tmp")
        tmp.unlink(missing_ok=True)
        env = dict(os.environ, PROBE_OUT=str(tmp))
        proc = subprocess.run([mvnw(work), "-B", "-o", "-q", "clean", "test", "-Djacoco.skip=true",
                               "-Dmaven.test.failure.ignore=true", f"-Dtest={subject}Test"],
                              cwd=work, env=env, stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
                              text=True, encoding="utf-8", errors="replace")
        compiled = "COMPILATION ERROR" not in proc.stdout and tmp.exists()
        if compiled:
            tmp.replace(dest)
        status.append({"config": config, "subject": subject, "run": run, "compiled": compiled})
        print(f"[{k}/{len(suites)}] {config} {subject} {run}: {'ok' if compiled else 'no data (did not compile?)'}", flush=True)
    if status:
        with (out / "run_status.csv").open("a", newline="", encoding="utf-8") as fh:
            w = csv.DictWriter(fh, fieldnames=["config", "subject", "run", "compiled"])
            if fh.tell() == 0:
                w.writeheader()
            w.writerows(status)


# ---------------------------------------------------------------- obligations / 义务

def num(x):
    return Decimal(str(x)) if isinstance(x, (int, float, Decimal)) and not isinstance(x, bool) else None


def depth(expr: str) -> int:
    d = m = 0
    for c in expr:
        if c == "(":
            d += 1; m = max(m, d)
        elif c == ")":
            d -= 1
    return m


def words(text: str) -> list[str]:
    return [w for w in re.split(r"[ \t\n]+", text) if w]


def calls(rows, method):
    return [r[1:] for r in rows if r[0] == method]


def any_call(rows, methods, pred):
    for m in methods:
        for a in calls(rows, m):
            try:
                if pred(*a):
                    return True
            except (TypeError, IndexError, ValueError, ArithmeticError):
                continue
    return False


# Obligation = (category, id, description, predicate over the list of logged rows)
# 义务 = （类别，编号，说明，基于记录的谓词）
OBLIGATIONS = {
    "ShippingCostCalculator": [
        ("NULL", "weight-null", "weightKg is null", lambda R: any_call(R, ["quote"], lambda w, z, e, s, p: w is None)),
        ("NULL", "zone-null", "zone is null", lambda R: any_call(R, ["quote"], lambda w, z, e, s, p: z is None)),
        ("NULL", "subtotal-null", "orderSubtotal is null", lambda R: any_call(R, ["quote"], lambda w, z, e, s, p: s is None)),
        ("NULL", "promo-null", "promoCode is null (means no code)", lambda R: any_call(R, ["quote"], lambda w, z, e, s, p: p is None)),
        ("NEGATIVE", "weight-neg", "weightKg < 0", lambda R: any_call(R, ["quote"], lambda w, z, e, s, p: num(w) is not None and num(w) < 0)),
        ("NEGATIVE", "subtotal-neg", "orderSubtotal < 0", lambda R: any_call(R, ["quote"], lambda w, z, e, s, p: num(s) is not None and num(s) < 0)),
        ("ZERO_EMPTY", "weight-zero", "weightKg == 0", lambda R: any_call(R, ["quote"], lambda w, z, e, s, p: num(w) == 0)),
        ("ZERO_EMPTY", "subtotal-zero", "orderSubtotal == 0", lambda R: any_call(R, ["quote"], lambda w, z, e, s, p: num(s) == 0)),
        ("ZERO_EMPTY", "promo-empty", "promoCode is the empty string", lambda R: any_call(R, ["quote"], lambda w, z, e, s, p: p == "")),
        ("BOUNDARY", "weight-30", "weightKg == 30 (maximum, allowed)", lambda R: any_call(R, ["quote"], lambda w, z, e, s, p: num(w) == 30)),
        ("BOUNDARY", "weight-over-30", "30 < weightKg <= 31 (just over the maximum)", lambda R: any_call(R, ["quote"], lambda w, z, e, s, p: num(w) is not None and 30 < num(w) <= 31)),
        ("BOUNDARY", "weight-20", "weightKg == 20 (no heavy surcharge)", lambda R: any_call(R, ["quote"], lambda w, z, e, s, p: num(w) == 20)),
        ("BOUNDARY", "weight-over-20", "20 < weightKg <= 21 (just heavy)", lambda R: any_call(R, ["quote"], lambda w, z, e, s, p: num(w) is not None and 20 < num(w) <= 21)),
        ("BOUNDARY", "subtotal-75", "orderSubtotal == 75.00 (free-shipping threshold)", lambda R: any_call(R, ["quote"], lambda w, z, e, s, p: num(s) == 75)),
        ("BOUNDARY", "subtotal-under-75", "74 <= orderSubtotal < 75 (just below the threshold)", lambda R: any_call(R, ["quote"], lambda w, z, e, s, p: num(s) is not None and 74 <= num(s) < 75)),
    ],
    "TextWrapper": [
        ("NULL", "text-null", "text is null (wrap or justify)", lambda R: any_call(R, ["wrap", "justify"], lambda t, w: t is None)),
        ("NULL", "s-null", "truncate: s is null", lambda R: any_call(R, ["truncate"], lambda s, m, e: s is None)),
        ("NULL", "ellipsis-null", "truncate: ellipsis is null", lambda R: any_call(R, ["truncate"], lambda s, m, e: e is None)),
        ("NEGATIVE", "width-neg", "width < 0", lambda R: any_call(R, ["wrap", "justify"], lambda t, w: w < 0)),
        ("NEGATIVE", "maxlen-neg", "truncate: maxLength < 0", lambda R: any_call(R, ["truncate"], lambda s, m, e: m < 0)),
        ("ZERO_EMPTY", "width-zero", "width == 0", lambda R: any_call(R, ["wrap", "justify"], lambda t, w: w == 0)),
        ("ZERO_EMPTY", "text-empty", "text is the empty string", lambda R: any_call(R, ["wrap", "justify"], lambda t, w: t == "")),
        ("ZERO_EMPTY", "text-blank", "text is whitespace only", lambda R: any_call(R, ["wrap", "justify"], lambda t, w: isinstance(t, str) and t != "" and t.strip(" \t\n") == "")),
        ("ZERO_EMPTY", "maxlen-zero", "truncate: maxLength == 0", lambda R: any_call(R, ["truncate"], lambda s, m, e: m == 0)),
        ("ZERO_EMPTY", "ellipsis-empty", "truncate: ellipsis is empty", lambda R: any_call(R, ["truncate"], lambda s, m, e: e == "")),
        ("BOUNDARY", "width-1", "width == 1 (minimum)", lambda R: any_call(R, ["wrap", "justify"], lambda t, w: w == 1)),
        ("BOUNDARY", "word-eq-width", "a word exactly as long as width", lambda R: any_call(R, ["wrap", "justify"], lambda t, w: isinstance(t, str) and any(len(x) == w for x in words(t)))),
        ("BOUNDARY", "word-width-plus-1", "a word exactly one longer than width", lambda R: any_call(R, ["wrap", "justify"], lambda t, w: isinstance(t, str) and any(len(x) == w + 1 for x in words(t)))),
        ("BOUNDARY", "s-eq-max", "truncate: s.length == maxLength (fits exactly)", lambda R: any_call(R, ["truncate"], lambda s, m, e: isinstance(s, str) and len(s) == m)),
        ("BOUNDARY", "s-max-plus-1", "truncate: s.length == maxLength + 1", lambda R: any_call(R, ["truncate"], lambda s, m, e: isinstance(s, str) and len(s) == m + 1)),
        ("BOUNDARY", "ell-eq-max", "truncate: ellipsis.length == maxLength (allowed)", lambda R: any_call(R, ["truncate"], lambda s, m, e: isinstance(e, str) and len(e) == m)),
        ("BOUNDARY", "ell-max-plus-1", "truncate: ellipsis.length == maxLength + 1 (rejected)", lambda R: any_call(R, ["truncate"], lambda s, m, e: isinstance(e, str) and len(e) == m + 1)),
    ],
    "TokenBucketRateLimiter": [
        ("NULL", "clock-null", "clock is null", lambda R: any_call(R, ["ctor"], lambda c, r, p, k: k is None)),
        ("NEGATIVE", "capacity-neg", "capacity < 0", lambda R: any_call(R, ["ctor"], lambda c, r, p, k: c < 0)),
        ("NEGATIVE", "refill-neg", "refillTokens < 0", lambda R: any_call(R, ["ctor"], lambda c, r, p, k: r < 0)),
        ("NEGATIVE", "period-neg", "refillPeriodNanos < 0", lambda R: any_call(R, ["ctor"], lambda c, r, p, k: p < 0)),
        ("NEGATIVE", "permits-neg", "permits < 0", lambda R: any_call(R, ["tryAcquire", "nanosUntilAvailable"], lambda n, cap: n < 0)),
        ("ZERO_EMPTY", "capacity-zero", "capacity == 0", lambda R: any_call(R, ["ctor"], lambda c, r, p, k: c == 0)),
        ("ZERO_EMPTY", "refill-zero", "refillTokens == 0", lambda R: any_call(R, ["ctor"], lambda c, r, p, k: r == 0)),
        ("ZERO_EMPTY", "period-zero", "refillPeriodNanos == 0", lambda R: any_call(R, ["ctor"], lambda c, r, p, k: p == 0)),
        ("ZERO_EMPTY", "permits-zero", "permits == 0", lambda R: any_call(R, ["tryAcquire", "nanosUntilAvailable"], lambda n, cap: n == 0)),
        ("BOUNDARY", "capacity-1", "capacity == 1 (minimum)", lambda R: any_call(R, ["ctor"], lambda c, r, p, k: c == 1)),
        ("BOUNDARY", "permits-eq-cap", "permits == capacity (allowed)", lambda R: any_call(R, ["tryAcquire", "nanosUntilAvailable"], lambda n, cap: n == cap)),
        ("BOUNDARY", "permits-cap-plus-1", "permits == capacity + 1 (rejected)", lambda R: any_call(R, ["tryAcquire", "nanosUntilAvailable"], lambda n, cap: n == cap + 1)),
    ],
    "BankAccount": [
        ("NULL", "id-null", "id is null", lambda R: any_call(R, ["ctor"], lambda i, o, c: i is None)),
        ("NULL", "clock-null", "clock is null", lambda R: any_call(R, ["ctor"], lambda i, o, c: c is None)),
        ("NULL", "target-null", "transfer target is null", lambda R: any_call(R, ["transferTo"], lambda t, c: t is None)),
        ("NEGATIVE", "overdraft-neg", "overdraftLimitCents < 0", lambda R: any_call(R, ["ctor"], lambda i, o, c: o < 0)),
        ("NEGATIVE", "deposit-neg", "deposit < 0", lambda R: any_call(R, ["deposit"], lambda c: c < 0)),
        ("NEGATIVE", "withdraw-neg", "withdraw < 0", lambda R: any_call(R, ["withdraw"], lambda c: c < 0)),
        ("NEGATIVE", "transfer-neg", "transfer < 0", lambda R: any_call(R, ["transferTo"], lambda t, c: c < 0)),
        ("ZERO_EMPTY", "id-empty", "id is the empty string", lambda R: any_call(R, ["ctor"], lambda i, o, c: i == "")),
        ("ZERO_EMPTY", "id-blank", "id is whitespace only", lambda R: any_call(R, ["ctor"], lambda i, o, c: isinstance(i, str) and i != "" and i.strip() == "")),
        ("ZERO_EMPTY", "overdraft-zero", "overdraftLimitCents == 0", lambda R: any_call(R, ["ctor"], lambda i, o, c: o == 0)),
        ("ZERO_EMPTY", "deposit-zero", "deposit == 0", lambda R: any_call(R, ["deposit"], lambda c: c == 0)),
        ("ZERO_EMPTY", "withdraw-zero", "withdraw == 0", lambda R: any_call(R, ["withdraw"], lambda c: c == 0)),
        ("ZERO_EMPTY", "transfer-zero", "transfer == 0", lambda R: any_call(R, ["transferTo"], lambda t, c: c == 0)),
        ("BOUNDARY", "deposit-max", "deposit == MAX_DEPOSIT_CENTS (allowed)", lambda R: any_call(R, ["deposit"], lambda c: c == 1_000_000)),
        ("BOUNDARY", "deposit-max-plus-1", "deposit == MAX_DEPOSIT_CENTS + 1 (rejected)", lambda R: any_call(R, ["deposit"], lambda c: c == 1_000_001)),
        ("BOUNDARY", "amount-1", "an amount of exactly 1 cent", lambda R: any_call(R, ["deposit", "withdraw"], lambda c: c == 1) or any_call(R, ["transferTo"], lambda t, c: c == 1)),
        ("BOUNDARY", "withdraw-daily", "one withdrawal or transfer of exactly the daily limit", lambda R: any_call(R, ["withdraw"], lambda c: c == 50_000) or any_call(R, ["transferTo"], lambda t, c: c == 50_000)),
        ("BOUNDARY", "withdraw-daily-plus-1", "one withdrawal or transfer of daily limit + 1", lambda R: any_call(R, ["withdraw"], lambda c: c == 50_001) or any_call(R, ["transferTo"], lambda t, c: c == 50_001)),
    ],
    "LruCache": [
        ("NULL", "key-null", "a null key (any key method)", lambda R: any_call(R, ["get", "peek", "containsKey", "remove"], lambda k: k is None) or any_call(R, ["put"], lambda k, v: k is None)),
        ("NULL", "value-null", "put with a null value", lambda R: any_call(R, ["put"], lambda k, v: v is None)),
        ("NEGATIVE", "capacity-neg", "capacity < 0", lambda R: any_call(R, ["ctor"], lambda c: c < 0)),
        ("NEGATIVE", "resize-neg", "resize to < 0", lambda R: any_call(R, ["resize"], lambda n, size: n < 0)),
        ("ZERO_EMPTY", "capacity-zero", "capacity == 0", lambda R: any_call(R, ["ctor"], lambda c: c == 0)),
        ("ZERO_EMPTY", "resize-zero", "resize to 0", lambda R: any_call(R, ["resize"], lambda n, size: n == 0)),
        ("ZERO_EMPTY", "resize-empty", "resize an empty cache", lambda R: any_call(R, ["resize"], lambda n, size: size == 0)),
        ("BOUNDARY", "capacity-1", "capacity == 1 (minimum)", lambda R: any_call(R, ["ctor"], lambda c: c == 1)),
        ("BOUNDARY", "resize-1", "resize to 1 (minimum)", lambda R: any_call(R, ["resize"], lambda n, size: n == 1)),
        ("BOUNDARY", "resize-eq-size", "resize to exactly the current size (no eviction)", lambda R: any_call(R, ["resize"], lambda n, size: n == size and size > 0)),
        ("BOUNDARY", "resize-size-minus-1", "resize to current size - 1 (evicts exactly one)", lambda R: any_call(R, ["resize"], lambda n, size: n == size - 1 and n >= 1)),
    ],
    "ExpressionEvaluator": [
        ("NULL", "map-null", "variables map is null", lambda R: any_call(R, ["ctor"], lambda m: m is None)),
        ("NULL", "map-null-entry", "variables map with a null key or value", lambda R: any_call(R, ["ctor"], lambda m: m in ("nullkey", "nullvalue"))),
        ("NULL", "expr-null", "expression is null", lambda R: any_call(R, ["evaluate"], lambda e: e is None)),
        ("NEGATIVE", "neg-exponent", "a negative exponent (e.g. 2 ^ -1)", lambda R: any_call(R, ["evaluate"], lambda e: isinstance(e, str) and re.search(r"\^\s*-", e) is not None)),
        ("NEGATIVE", "neg-dividend", "a negative dividend with / or %", lambda R: any_call(R, ["evaluate"], lambda e: isinstance(e, str) and re.search(r"-\s*\d+\s*[/%]", e) is not None)),
        ("ZERO_EMPTY", "expr-empty", "expression is the empty string", lambda R: any_call(R, ["evaluate"], lambda e: e == "")),
        ("ZERO_EMPTY", "expr-blank", "expression is whitespace only", lambda R: any_call(R, ["evaluate"], lambda e: isinstance(e, str) and e != "" and e.strip() == "")),
        ("ZERO_EMPTY", "div-zero", "division or remainder by literal 0", lambda R: any_call(R, ["evaluate"], lambda e: isinstance(e, str) and re.search(r"[/%]\s*0(?!\d)", e) is not None)),
        ("ZERO_EMPTY", "zero-pow-zero", "0 ^ 0", lambda R: any_call(R, ["evaluate"], lambda e: isinstance(e, str) and re.search(r"(?<!\d)0\s*\^\s*0(?!\d)", e) is not None)),
        ("BOUNDARY", "long-max", "the literal Long.MAX_VALUE (9223372036854775807)", lambda R: any_call(R, ["evaluate"], lambda e: isinstance(e, str) and "9223372036854775807" in e)),
        ("BOUNDARY", "literal-too-big", "a literal just over Long.MAX_VALUE (rejected)", lambda R: any_call(R, ["evaluate"], lambda e: isinstance(e, str) and "9223372036854775808" in e)),
        ("BOUNDARY", "depth-32", "parentheses nested exactly 32 deep (allowed)", lambda R: any_call(R, ["evaluate"], lambda e: isinstance(e, str) and depth(e) == 32)),
        ("BOUNDARY", "depth-33", "parentheses nested exactly 33 deep (rejected)", lambda R: any_call(R, ["evaluate"], lambda e: isinstance(e, str) and depth(e) == 33)),
    ],
}
CATEGORIES = ["NULL", "NEGATIVE", "ZERO_EMPTY", "BOUNDARY"]


def load_rows(path: Path) -> list:
    rows = []
    for line in path.read_text(encoding="utf-8").splitlines():
        if line.strip():
            rows.append(json.loads(line, parse_float=Decimal))
    return rows


def cmd_score(args) -> None:
    out = args.out
    detail, summary = [], []
    for f in sorted((out / "args").glob("*.jsonl")):
        config, subject, run = f.stem.split("__")
        rows = load_rows(f)
        met_by_cat = {c: [0, 0] for c in CATEGORIES}
        for cat, oid, desc, pred in OBLIGATIONS[subject]:
            met = bool(pred(rows))
            met_by_cat[cat][0] += met
            met_by_cat[cat][1] += 1
            detail.append({"config": config, "subject": subject, "run": run, "category": cat,
                           "obligation": oid, "description": desc, "met": int(met)})
        total_met = sum(v[0] for v in met_by_cat.values())
        total = sum(v[1] for v in met_by_cat.values())
        rec = {"config": config, "subject": subject, "run": run, "distinct_calls": len(rows),
               "met": total_met, "total": total}
        for c in CATEGORIES:
            rec[f"{c}_met"], rec[f"{c}_total"] = met_by_cat[c]
        summary.append(rec)
    for name, data in (("obligations_detail.csv", detail), ("obligations_per_suite.csv", summary)):
        with (out / name).open("w", newline="", encoding="utf-8") as fh:
            w = csv.DictWriter(fh, fieldnames=list(data[0]))
            w.writeheader()
            w.writerows(data)
    print(f"scored {len(summary)} suites -> {out / 'obligations_per_suite.csv'}")


def main() -> None:
    p = argparse.ArgumentParser()
    sub = p.add_subparsers(dest="cmd", required=True)
    r = sub.add_parser("run")
    r.add_argument("--generated", type=Path, default=ROOT / "generated")
    r.add_argument("--out", type=Path, default=ROOT / "results" / "blindspot")
    r.add_argument("--force", action="store_true")
    s = sub.add_parser("score")
    s.add_argument("--out", type=Path, default=ROOT / "results" / "blindspot")
    args = p.parse_args()
    {"run": cmd_run, "score": cmd_score}[args.cmd](args)


if __name__ == "__main__":
    main()
