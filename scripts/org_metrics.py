"""Objective organization / naming metrics for one generated JUnit 5 suite.
测试代码"组织与命名"的客观指标（教授 10/12 要求补充测试质量的人工观察，这里先给出可自动统计的部分）。

Per suite / 每份测试:
  nested_groups        number of @Nested classes (grouping by behaviour)      用 @Nested 分组的数量
  display_name_ratio   share of test methods with @DisplayName                带可读名字的测试比例
  parameterized_ratio  share of @ParameterizedTest methods                    参数化测试比例
  duplicate_tests      test methods whose body is identical to an earlier one 方法体与前面某个测试完全相同
  no_assert_tests      test methods with no assert*/fail call                 没有任何断言的测试
  name_words_median    words in the method name (camelCase / snake_case)      名字里的单词数（越多越能说明意图）
  generic_names        names like test1, testMethod, test                     无意义的名字
"""
import re
import statistics as st

from smells import ASSERT_CALL, strip_comments_and_strings, test_methods

GENERIC = re.compile(r"^(test\d*|test_?case\d*|testMethod\d*|t\d+|method\d+)$", re.I)


def name_of(header: str) -> str:
    m = re.search(r"\bvoid\s+(\w+)\s*\(", header)
    return m.group(1) if m else ""


def words(name: str) -> int:
    parts = re.sub(r"([a-z0-9])([A-Z])", r"\1 \2", name).replace("_", " ").split()
    parts = [p for p in parts if p.lower() != "test"]
    return len(parts)


def analyze(source: str) -> dict:
    clean = strip_comments_and_strings(source)
    methods = test_methods(clean, source)
    n = len(methods)
    if n == 0:
        return {"tests": 0}
    # A duplicate has the same body AND the same test data: parameterized tests often share a body
    # but get different rows from @CsvSource / @ValueSource, so the annotations are part of the key.
    # 重复 = 方法体相同且测试数据相同；参数化测试常共用方法体但数据不同，所以把注解也算进比较
    seen, dup = set(), 0
    for m in methods:
        header = re.sub(r"\bvoid\s+\w+", "void", m["raw_header"])
        header = re.sub(r'@DisplayName\s*\(\s*"(?:\\.|[^"\\])*"\s*\)', "", header)
        key = re.sub(r"\s+", "", header + "|" + m["raw_body"])
        if m["raw_body"].strip() and key in seen:
            dup += 1
        seen.add(key)
    names = [name_of(m["header"]) for m in methods]
    return {
        "tests": n,
        "nested_groups": len(re.findall(r"@Nested\b", clean)),
        "display_name_ratio": round(sum("@DisplayName" in m["header"] for m in methods) / n, 3),
        "parameterized_ratio": round(sum(m["parameterized"] for m in methods) / n, 3),
        "duplicate_tests": dup,
        "no_assert_tests": sum(not ASSERT_CALL.search(m["body"]) for m in methods),
        "name_words_median": st.median(words(x) for x in names if x) if any(names) else 0,
        "generic_names": sum(bool(GENERIC.match(x)) for x in names),
    }


if __name__ == "__main__":
    import json
    import sys
    from pathlib import Path
    for p in sys.argv[1:]:
        print(p, json.dumps(analyze(Path(p).read_text(encoding="utf-8"))))
