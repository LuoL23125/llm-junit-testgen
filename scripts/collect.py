"""Collection helper for the manual web-UI protocol (see PROTOCOL.md).
网页版手动收集助手：按随机顺序给出下一条任务，复制 prompt，保存回答并记日志。

Commands:
    python scripts/collect.py plan               # create collection_plan.csv (once)
    python scripts/collect.py next               # show next task, copy its prompt to the clipboard
    python scripts/collect.py save --shown "Claude Opus 5.5" [--notes "..."]
                                                 # save the clipboard (copied answer) for the current task
    python scripts/collect.py invalidate <task_id> --reason "..."   # discard a bad collection, re-queue it
    python scripts/collect.py status             # progress per config

Batch mode (paste everything first, process once) / 批量模式（先全部粘贴，最后一次处理）:
    python scripts/collect.py inbox              # create inbox/<task>.txt for every pending task + CHECKLIST.md
    python scripts/collect.py ingest             # validate filled inbox files, save them, log them, report progress
"""
import argparse
import csv
import json
import random
import re
import shutil
import subprocess
from datetime import datetime
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
PLAN = ROOT / "collection_plan.csv"
LOG = ROOT / "collection_log.csv"
CONFIGS = json.loads((ROOT / "configs.json").read_text(encoding="utf-8"))
SUBJECTS = sorted(p.stem for p in (ROOT / "junit-eval/src/main/java/edu/neu/testgen").glob("*.java"))
PROMPT_VERSION = "v2"
INBOX = ROOT / "inbox"
SEPARATOR = "==== paste the model's FULL answer below this line ===="
TASKS_PER_DAY = 24
PLAN_FIELDS = ["task_id", "order", "run", "config", "subject", "status"]
LOG_FIELDS = ["task_id", "timestamp_local", "config", "ui", "setting", "model_name_shown",
              "thinking_observed", "subject", "run", "prompt_version", "chars", "notes"]


def clipboard_get() -> str:
    out = subprocess.run(
        ["powershell", "-NoProfile", "-Command",
         "[Console]::OutputEncoding=[Text.Encoding]::UTF8; Get-Clipboard -Raw"],
        capture_output=True, text=True, encoding="utf-8")
    return out.stdout


def clipboard_set_file(path: Path) -> None:
    subprocess.run(["powershell", "-NoProfile", "-Command",
                    f"Get-Content -Raw -Encoding UTF8 '{path}' | Set-Clipboard"], check=True)


def read_plan() -> list[dict]:
    with PLAN.open(encoding="utf-8") as f:
        return list(csv.DictReader(f))


def write_plan(rows: list[dict]) -> None:
    with PLAN.open("w", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=PLAN_FIELDS)
        w.writeheader()
        w.writerows(rows)


def cmd_plan(args) -> None:
    if PLAN.exists() and not args.force:
        raise SystemExit(f"{PLAN.name} already exists (use --force to overwrite)")
    rng = random.Random(args.seed)
    configs = [c["id"] for c in CONFIGS["configs"]]
    rows = []
    # Whole replicate batches: all run1 tasks (shuffled), then all run2, then run3.
    # Stopping early still leaves a balanced design, and each batch spreads over time.
    # 按批次排：先打乱做完所有 run1，再 run2、run3。中途停下设计仍然平衡，也把时间影响分散开。
    for run in range(1, CONFIGS["runs_per_cell"] + 1):
        batch = [(c, s) for c in configs for s in SUBJECTS]
        rng.shuffle(batch)
        rows += [{"run": run, "config": c, "subject": s} for c, s in batch]
    for i, r in enumerate(rows, 1):
        r.update(task_id=f"T{i:03d}", order=i, status="pending")
    write_plan(rows)
    print(f"wrote {PLAN.name}: {len(rows)} tasks (seed {args.seed})")


def current_task(rows: list[dict]) -> dict | None:
    return next((r for r in rows if r["status"] == "pending"), None)


def config_info(config_id: str) -> dict:
    return next(c for c in CONFIGS["configs"] + CONFIGS.get("optional_configs", []) if c["id"] == config_id)


def cmd_next(args) -> None:
    task = current_task(read_plan())
    if task is None:
        print("All tasks done.")
        return
    info = config_info(task["config"])
    prompt = ROOT / "prompts" / "filled" / PROMPT_VERSION / f"{task['subject']}.txt"
    clipboard_set_file(prompt)
    print(f"""
{task['task_id']}  run{task['run']}  {task['config']}  x  {task['subject']}
  1. Open a NEW chat on {info['ui']}  ({info['setting']})
  2. Memory/personalization OFF, web search OFF
  3. Paste (the prompt is already on your clipboard) and send
  4. Copy the FIRST answer (copy button), then run:
       python scripts/collect.py save --shown "<model name shown in the UI>"
""")


def cmd_save(args) -> None:
    rows = read_plan()
    task = current_task(rows)
    if task is None:
        raise SystemExit("No pending task")
    text = clipboard_get()
    if not re.search(rf"class\s+{task['subject']}Test\b", text):
        raise SystemExit(f"Clipboard does not contain 'class {task['subject']}Test' - did you copy the answer?")
    out = ROOT / "generated" / task["config"] / task["subject"] / f"run{task['run']}" / f"{task['subject']}Test.java"
    if out.exists():
        raise SystemExit(f"{out} already exists")
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(text, encoding="utf-8")
    info = config_info(task["config"])
    new_log = not LOG.exists()
    with LOG.open("a", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=LOG_FIELDS)
        if new_log:
            w.writeheader()
        w.writerow({
            "task_id": task["task_id"],
            "timestamp_local": datetime.now().astimezone().isoformat(timespec="seconds"),
            "config": task["config"], "ui": info["ui"], "setting": info["setting"],
            "model_name_shown": args.shown, "thinking_observed": args.thinking,
            "subject": task["subject"], "run": task["run"],
            "prompt_version": PROMPT_VERSION, "chars": len(text), "notes": args.notes or "",
        })
    task["status"] = "done"
    write_plan(rows)
    done = sum(r["status"] == "done" for r in rows)
    print(f"saved {out.relative_to(ROOT)}  ({done}/{len(rows)} done)")


def cmd_invalidate(args) -> None:
    rows = read_plan()
    task = next((r for r in rows if r["task_id"] == args.task_id), None)
    if task is None:
        raise SystemExit(f"unknown task {args.task_id}")
    src = ROOT / "generated" / task["config"] / task["subject"] / f"run{task['run']}"
    if src.exists():
        dest = ROOT / "invalid" / f"{task['task_id']}_{datetime.now():%Y%m%d%H%M%S}"
        dest.parent.mkdir(exist_ok=True)
        shutil.move(str(src), str(dest))
    with LOG.open("a", newline="", encoding="utf-8") as f:
        csv.DictWriter(f, fieldnames=LOG_FIELDS).writerow({
            "task_id": task["task_id"], "timestamp_local": datetime.now().astimezone().isoformat(timespec="seconds"),
            "config": task["config"], "subject": task["subject"], "run": task["run"],
            "notes": f"INVALIDATED: {args.reason}"})
    # Re-queue right away so the next `next` redoes it
    task["status"] = "pending"
    rows.remove(task)
    rows.insert(next((i for i, r in enumerate(rows) if r["status"] == "pending"), len(rows)), task)
    write_plan(rows)
    print(f"{task['task_id']} invalidated and re-queued")


def cmd_status(args) -> None:
    rows = read_plan()
    by_config = {}
    for r in rows:
        d = by_config.setdefault(r["config"], [0, 0])
        d[1] += 1
        d[0] += r["status"] == "done"
    for c, (done, total) in by_config.items():
        print(f"{c:<20} {done:>3}/{total}")
    print(f"{'TOTAL':<20} {sum(d for d, _ in by_config.values()):>3}/{len(rows)}")


def inbox_name(task: dict) -> str:
    return f"{task['task_id']}_run{task['run']}_{task['config']}_{task['subject']}.txt"


def cmd_inbox(args) -> None:
    """Create one template file per pending task, plus an ordered checklist.
    为每个未完成的任务建一个模板文件，并生成按顺序排好的清单。"""
    rows = read_plan()
    INBOX.mkdir(exist_ok=True)
    created = 0
    for task in rows:
        path = INBOX / inbox_name(task)
        if task["status"] == "done" or path.exists():
            continue
        path.write_text(f"model_shown: \nthinking: \nnotes: \n{SEPARATOR}\n", encoding="utf-8")
        created += 1
    lines = ["# Collection checklist (fixed random order, seed 7945)", "",
             "Each row: open a NEW chat on the site with the setting shown, paste the prompt file, "
             "then paste the FIRST answer into the inbox file and fill `model_shown:`.", "",
             "| | Task | Site | Setting | Prompt to paste | Inbox file |", "|---|---|---|---|---|---|"]
    for i, task in enumerate(rows):
        if i % TASKS_PER_DAY == 0:
            lines.append(f"| | **Day {i // TASKS_PER_DAY + 1}** | | | | |")
        info = config_info(task["config"])
        box = "x" if task["status"] == "done" else " "
        # Links are relative to CHECKLIST.md (in v2/), so they open with Ctrl+click in VSCode
        # 链接相对于 v2/CHECKLIST.md，在 VSCode 里 Ctrl+点击即可打开
        lines.append(f"| [{box}] | {task['task_id']} run{task['run']} | {info['ui']} | {info['setting']} | "
                     f"[{task['subject']}.txt](prompts/filled/{PROMPT_VERSION}/{task['subject']}.txt) | "
                     f"[{task['task_id']}](inbox/{inbox_name(task)}) |")
    (ROOT / "CHECKLIST.md").write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"created {created} inbox files in {INBOX.relative_to(ROOT)}/, wrote CHECKLIST.md")


THINKING_VALUES = {"no", "yes", "auto"}


def parse_inbox(path: Path) -> tuple[dict, str]:
    """Return ({model_shown, thinking, notes}, answer)."""
    text = path.read_text(encoding="utf-8")
    head, _, answer = text.partition(SEPARATOR)
    fields = {}
    for key in ("model_shown", "thinking", "notes"):
        m = re.search(rf"^{key}:[ \t]*(.*)$", head, re.M)
        fields[key] = m.group(1).strip() if m else ""
    return fields, answer.strip()


def cmd_ingest(args) -> None:
    """Save every filled inbox file; report empty / incomplete ones.
    处理所有已填好的 inbox 文件，列出空的和有问题的。"""
    rows = read_plan()
    done_dir = INBOX / "_ingested"
    ingested, problems, empty = 0, [], 0
    for task in rows:
        path = INBOX / inbox_name(task)
        if task["status"] == "done" or not path.exists():
            continue
        fields, answer = parse_inbox(path)
        shown, notes, thinking = fields["model_shown"], fields["notes"], fields["thinking"].lower()
        if not answer:
            empty += 1
            continue
        if not shown:
            problems.append(f"{path.name}: answer pasted but model_shown is empty")
            continue
        if thinking not in THINKING_VALUES:
            problems.append(f"{path.name}: thinking must be no / yes / auto (got '{thinking}')")
            continue
        if not re.search(rf"class\s+{task['subject']}Test\b", answer):
            problems.append(f"{path.name}: no 'class {task['subject']}Test' found - wrong answer pasted?")
            continue
        out = ROOT / "generated" / task["config"] / task["subject"] / f"run{task['run']}" / f"{task['subject']}Test.java"
        if out.exists():
            problems.append(f"{path.name}: {out.relative_to(ROOT)} already exists")
            continue
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_text(answer + "\n", encoding="utf-8")
        info = config_info(task["config"])
        new_log = not LOG.exists()
        with LOG.open("a", newline="", encoding="utf-8") as f:
            w = csv.DictWriter(f, fieldnames=LOG_FIELDS)
            if new_log:
                w.writeheader()
            # The inbox file's last-modified time is when the answer was pasted
            # inbox 文件的修改时间 = 粘贴回答的时间，作为收集时间
            pasted = datetime.fromtimestamp(path.stat().st_mtime).astimezone()
            w.writerow({"task_id": task["task_id"], "timestamp_local": pasted.isoformat(timespec="seconds"),
                        "config": task["config"], "ui": info["ui"], "setting": info["setting"],
                        "model_name_shown": shown, "thinking_observed": thinking,
                        "subject": task["subject"], "run": task["run"],
                        "prompt_version": PROMPT_VERSION, "chars": len(answer), "notes": notes})
        done_dir.mkdir(exist_ok=True)
        shutil.move(str(path), str(done_dir / path.name))
        task["status"] = "done"
        ingested += 1
    write_plan(rows)
    done = sum(r["status"] == "done" for r in rows)
    print(f"ingested {ingested} new answers; {empty} inbox files still empty")
    for p in problems:
        print("  PROBLEM:", p)
    bar = "#" * (done * 30 // len(rows))
    print(f"progress [{bar:<30}] {done}/{len(rows)}")
    if done == len(rows):
        print(f"ALL {len(rows)} COLLECTED - next: python scripts/evaluate.py")
    if ingested:
        cmd_inbox(args)  # refresh checkboxes in CHECKLIST.md


def main() -> None:
    p = argparse.ArgumentParser()
    sub = p.add_subparsers(dest="cmd", required=True)
    sp = sub.add_parser("plan"); sp.add_argument("--seed", type=int, default=7945); sp.add_argument("--force", action="store_true")
    sub.add_parser("next")
    sp = sub.add_parser("save"); sp.add_argument("--shown", required=True); sp.add_argument("--notes")
    sp.add_argument("--thinking", required=True, choices=sorted(THINKING_VALUES))
    sp = sub.add_parser("invalidate"); sp.add_argument("task_id"); sp.add_argument("--reason", required=True)
    sub.add_parser("status")
    sub.add_parser("inbox")
    sub.add_parser("ingest")
    args = p.parse_args()
    {"plan": cmd_plan, "next": cmd_next, "save": cmd_save, "invalidate": cmd_invalidate,
     "status": cmd_status, "inbox": cmd_inbox, "ingest": cmd_ingest}[args.cmd](args)


if __name__ == "__main__":
    main()
