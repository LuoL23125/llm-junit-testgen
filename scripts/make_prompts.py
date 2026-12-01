"""Fill the prompt template with each v2 subject so it can be pasted into web chat UIs.
把每个被测类的源码填进 prompt 模板，生成可直接粘贴的完整 prompt。

Usage: python scripts/make_prompts.py [--version v2]
Output: prompts/filled/<version>/<Subject>.txt
"""
import argparse
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SUBJECT_DIR = ROOT / "junit-eval" / "src" / "main" / "java" / "edu" / "neu" / "testgen"


def load_template(version: str) -> str:
    md = (ROOT / "prompts" / f"junit_prompt_{version}.md").read_text(encoding="utf-8")
    match = re.search(r"````text\n(.*?)\n````", md, re.S)
    if not match:
        raise SystemExit(f"No ````text block found in junit_prompt_{version}.md")
    return match.group(1)


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--version", default="v2")
    args = parser.parse_args()

    template = load_template(args.version)
    out_dir = ROOT / "prompts" / "filled" / args.version
    out_dir.mkdir(parents=True, exist_ok=True)
    for src in sorted(SUBJECT_DIR.glob("*.java")):
        prompt = (template
                  .replace("{{CLASS_NAME}}", src.stem)
                  .replace("{{SOURCE_CODE}}", src.read_text(encoding="utf-8").rstrip()))
        (out_dir / f"{src.stem}.txt").write_text(prompt + "\n", encoding="utf-8")
        print(f"wrote {out_dir.relative_to(ROOT) / (src.stem + '.txt')}")


if __name__ == "__main__":
    main()
