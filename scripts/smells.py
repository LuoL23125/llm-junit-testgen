"""Static test-smell and size metrics for one JUnit 5 test file.
对单个 JUnit 5 测试文件做静态 test smell 与规模统计。

Smell definitions follow tsDetect (Peruma et al., 2020), simplified to regex-level heuristics:
smell 定义参照 tsDetect，简化成正则级别的启发式（不做类型解析，所以 Eager Test 等需要类型信息的 smell 不检测）。

| Smell | Heuristic (per test method) |
|---|---|
| Assertion Roulette | >= 2 assertions and at least one has no message argument |
| Empty Test | body has no statements |
| Unknown Test | no assert*/fail call (assertThrows counts as an assertion) |
| Conditional Test Logic | if / for / while / switch in the body |
| Exception Handling | try/catch or throw statement in the body |
| Sleepy Test | Thread.sleep |
| Redundant Print | System.out / System.err |
| Duplicate Assert | the same assertion statement appears twice |
| Redundant Assertion | assertEquals(x, x), assertTrue(true), assertFalse(false), assertNull(null) |
| Magic Number Test | an assertion has a numeric literal argument (informational, very common) |
| Disabled Test | @Disabled |
"""
import re

TEST_ANNOTATIONS = r"@(?:Test|ParameterizedTest|RepeatedTest|TestFactory|TestTemplate)\b"
ASSERT_CALL = re.compile(r"\b(assert\w*|fail)\s*\(")

SMELLS = [
    "assertion_roulette", "empty_test", "unknown_test", "conditional_logic",
    "exception_handling", "sleepy_test", "redundant_print", "duplicate_assert",
    "redundant_assertion", "magic_number", "disabled_test",
]
FIELDS = ["test_methods", "parameterized_methods", "test_loc", "assertions",
          "assertions_per_test", "smelly_test_ratio", *[f"smell_{s}" for s in SMELLS]]

# Number of arguments at which each assertion carries a message (last argument).
# 各断言方法"带 message"时的参数个数（message 是最后一个参数）
MESSAGE_ARITY = {
    "assertEquals": 3, "assertNotEquals": 3, "assertSame": 3, "assertNotSame": 3,
    "assertArrayEquals": 3, "assertIterableEquals": 3, "assertLinesMatch": 3,
    "assertTrue": 2, "assertFalse": 2, "assertNull": 2, "assertNotNull": 2,
    "assertThrows": 3, "assertThrowsExactly": 3, "assertDoesNotThrow": 2,
    "assertTimeout": 3, "assertInstanceOf": 3, "fail": 1, "assertAll": 99,
}


def strip_comments_and_strings(src: str) -> str:
    """Blank out comments and string/char literals so braces inside them are ignored.
    把注释和字符串内容换成空格，避免里面的括号干扰匹配。"""
    pattern = re.compile(r'//[^\n]*|/\*.*?\*/|"""(?:.|\n)*?"""|"(?:\\.|[^"\\\n])*"|\'(?:\\.|[^\'\\\n])*\'', re.S)

    def blank(m):
        text = m.group(0)
        if text.startswith('"') or text.startswith("'"):
            return text[0] + re.sub(r"[^\n]", " ", text[1:-1]) + text[-1]
        return re.sub(r"[^\n]", " ", text)
    return pattern.sub(blank, src)


def matching_brace(text: str, open_pos: int) -> int:
    depth = 0
    for i in range(open_pos, len(text)):
        if text[i] == "{":
            depth += 1
        elif text[i] == "}":
            depth -= 1
            if depth == 0:
                return i
    return len(text) - 1


def split_args(text: str, open_paren: int) -> tuple[list[tuple[int, int]], int]:
    """Split call arguments at top-level commas, starting at '('. Returns (arg spans, close index).
    Call it on comment/string-stripped text so commas inside literals do not split.
    在去掉字符串内容的文本上切分，字面量里的逗号不会误切。"""
    # Angle brackets are ignored: generic arguments inside assertion calls are rare
    # 不处理尖括号：断言参数里很少出现泛型
    depth, start, spans = 0, open_paren + 1, []
    for i in range(open_paren, len(text)):
        c = text[i]
        if c in "([{":
            depth += 1
        elif c in ")]}":
            depth -= 1
            if depth == 0:
                spans.append((start, i))
                return [(a, b) for a, b in spans if text[a:b].strip()], i
        elif c == "," and depth == 1:
            spans.append((start, i))
            start = i + 1
    return spans, len(text) - 1


METHOD_SIGNATURE = re.compile(r"\bvoid\s+\w+\s*\(")


def test_methods(clean: str, raw: str) -> list[dict]:
    methods = []
    seen = set()
    for m in re.finditer(TEST_ANNOTATIONS, clean):
        # Skip past the method signature first: annotations such as @ValueSource(strings = {"a"})
        # contain braces of their own, which must not be mistaken for the method body.
        # 先跳过方法签名：@ValueSource(strings = {...}) 这类注解自带花括号，不能当成方法体
        sig = METHOD_SIGNATURE.search(clean, m.end())
        if not sig:
            continue
        depth, close = 0, -1
        for i in range(sig.end() - 1, len(clean)):
            if clean[i] == "(":
                depth += 1
            elif clean[i] == ")":
                depth -= 1
                if depth == 0:
                    close = i
                    break
        brace = clean.find("{", close) if close >= 0 else -1
        if brace < 0 or brace in seen:
            continue
        seen.add(brace)
        header = clean[m.start():brace]
        end = matching_brace(clean, brace)
        methods.append({
            "header": header,
            "raw_header": raw[m.start():brace],
            "body": clean[brace + 1:end],
            "raw_body": raw[brace + 1:end],
            "parameterized": "@ParameterizedTest" in header,
        })
    return methods


def analyze_method(method: dict) -> set[str]:
    body, raw = method["body"], method["raw_body"]
    found = set()
    asserts = []
    for m in ASSERT_CALL.finditer(body):
        name = m.group(1)
        spans, close = split_args(body, m.end() - 1)
        args = [raw[a:b].strip() for a, b in spans]
        asserts.append((name, args, args, re.sub(r"\s+", "", raw[m.start():close + 1])))

    if not re.search(r"\S", body):
        found.add("empty_test")
    if not asserts:
        found.add("unknown_test")
    unmessaged = [a for a in asserts if len(a[1]) < MESSAGE_ARITY.get(a[0], 3)]
    if len(asserts) >= 2 and unmessaged:
        found.add("assertion_roulette")
    if re.search(r"\b(if|for|while|switch)\s*\(", body):
        found.add("conditional_logic")
    if re.search(r"\bcatch\s*\(|\bthrow\s+new\b", body):
        found.add("exception_handling")
    if "Thread.sleep" in body:
        found.add("sleepy_test")
    if re.search(r"System\.(out|err)\.", body):
        found.add("redundant_print")
    texts = [a[3] for a in asserts]
    if len(texts) != len(set(texts)):
        found.add("duplicate_assert")
    for name, args, raw_args, _ in asserts:
        if name in ("assertEquals", "assertSame") and len(raw_args) >= 2 and raw_args[0] == raw_args[1]:
            found.add("redundant_assertion")
        if (name, raw_args[:1]) in (("assertTrue", ["true"]), ("assertFalse", ["false"]), ("assertNull", ["null"])):
            found.add("redundant_assertion")
        if any(re.fullmatch(r"-?\d[\d_]*(\.\d+)?[lLdDfF]?", a) for a in raw_args):
            found.add("magic_number")
    if "@Disabled" in method["header"]:
        found.add("disabled_test")
    method["assert_count"] = len(asserts)
    return found


def analyze(source: str) -> dict:
    clean = strip_comments_and_strings(source)
    methods = test_methods(clean, source)
    counts = {s: 0 for s in SMELLS}
    smelly = 0
    for method in methods:
        found = analyze_method(method)
        for s in found:
            counts[s] += 1
        # magic_number alone is too common to count a test as smelly
        # 只有 magic number 不算"有 smell"，它在测试代码里太普遍
        smelly += bool(found - {"magic_number"})
    n = len(methods)
    assertions = sum(m.get("assert_count", 0) for m in methods)
    loc = sum(1 for line in source.splitlines() if line.strip())
    return {
        "test_methods": n,
        "parameterized_methods": sum(m["parameterized"] for m in methods),
        "test_loc": loc,
        "assertions": assertions,
        "assertions_per_test": f"{assertions / n:.2f}" if n else "",
        "smelly_test_ratio": f"{smelly / n:.3f}" if n else "",
        **{f"smell_{s}": counts[s] for s in SMELLS},
    }


if __name__ == "__main__":
    import json
    import sys
    from pathlib import Path
    for path in sys.argv[1:]:
        print(path, json.dumps(analyze(Path(path).read_text(encoding="utf-8")), indent=1))
