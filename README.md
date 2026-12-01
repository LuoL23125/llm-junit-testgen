# Can We Trust AI-Written Unit Tests? Replication Package

This repository contains the replication package for the master's project *Can We Trust AI-Written Unit Tests? A Comparative Study of LLM Chatbots Generating JUnit Tests across Vendors, Price Tiers, and Thinking Modes*. The project was done by Lei Luo for INFO 7945 at Northeastern University (Toronto), with Prof. Omar Badreldin as advisor.

Nine chatbot configurations, used through their public **websites**, were each asked to write JUnit 5 tests for six small Java classes. Each configuration got each class twice. That gives 9 × 6 × 2 = **108 test suites**, collected on 11–12 October 2026. Every suite was compiled and run on the correct classes. Each suite was then scored on five things:

- **coverage:** JaCoCo line and branch coverage;
- **seeded-fault detection:** 18 hand-written faults, 3 per class;
- **mutation score:** PIT STRONGER, 427 mutants;
- **test smells;**
- **cost.**

The full method and results are in [`docs/LLM_TestGen_Report.pdf`](docs/LLM_TestGen_Report.pdf). The defense slides are in [`docs/LLM_TestGen_Defense_slides.pdf`](docs/LLM_TestGen_Defense_slides.pdf).

## What is in this repository

| Path | Contents |
|---|---|
| `junit-eval/` | The Maven project with the six classes under test, in `src/main/java/edu/neu/testgen/`. All tool versions are pinned in `pom.xml`. |
| `faults/faults.json` | The 18 seeded faults. Each one is a find/replace edit on one class, with a description. |
| `prompts/` | The prompt template (`junit_prompt_v2.md`) and the six filled prompts that were pasted into the websites (`filled/v2/`). |
| `configs.json` | The nine configurations and the exact website settings. |
| `collection_plan.csv` | The randomized order of the chats (seed 7945). Rows for run 3 are listed but were never collected. |
| `collection_log.csv` | One row per chat: the timestamp to the second, the model name the website showed, and whether it thought. |
| `raw_responses/` | The 108 full answers exactly as copied from the websites, with a small header recording the model name and thinking. |
| `generated/<config>/<class>/run<N>/` | The test file taken from each answer, unedited. The evaluation extracts the Java code from it. |
| `validation/` | Reference test suites used only to check that the classes and the seeded faults behave as intended. They are **not** an experimental baseline (see the AI note below). |
| `scripts/` | The pipeline (see below). |
| `results/results.csv` | One row per suite with every metric. This is the main data file. |
| `results/analysis/` | Tables, statistics (`stats.md`), and figures produced by `analyze.py`. |
| `results/logs/` | The build and tool output for every suite, so that any single number can be traced back. The local path prefix was replaced with `<repo>`. |
| `results/blindspot/` | The input blind-spot analysis (report §6.10.3). It has its own README. |
| `results/failing_tests/` | The 142 tests that fail on correct code, each with its root-cause category (report §6.8). |
| `results/pit_census.csv`, `results/validation.csv` | The mutant count per class, and the results of the reference suites. |
| `docs/` | The report, the slides, and working notes. The notes in `docs/notes/` are mostly in Chinese: the collection protocol, the survey of each website's settings, and the literature list. |

### Configuration names

| id | Website and setting |
|---|---|
| `chatgpt` | chatgpt.com, free account, Think off |
| `gemini` | gemini.google.com, Gemini 3.8 Flash, thinking level Low |
| `llama` | meta.ai, Instant mode. The id is historical: the site shows no model name, and the report calls this configuration **Meta AI**. |
| `deepseek` / `deepseek-think` | chat.deepseek.com, DeepThink off / on, Search off |
| `claude-haiku` / `claude-sonnet` / `claude-opus` | claude.ai, Haiku / Sonnet / Opus 5.5, Effort Medium |
| `claude-opus-high` | claude.ai, Opus 5.5, Effort High |

## Requirements

- JDK 17 or newer. The classes compile to Java 17 bytecode; the study was run on JDK 25.
- Maven. The wrapper `junit-eval/mvnw` is included. Dependencies are downloaded on the first run and the runs after that work offline.
- Python 3.10 or newer, with `scipy` and `matplotlib`. The study used Python 3.13.

Pinned tool versions:

| Tool | Version |
|---|---|
| JUnit Jupiter | 5.14.4 |
| Maven Surefire | 3.6.0 |
| JaCoCo | 0.8.15 |
| PIT | 1.30.0 (STRONGER, `skipFailingTests=true`) |
| pitest-junit5-plugin | 1.2.3 |

## Reproducing the results

The package supports three levels of replication (report §8.2).

**1. Re-analysis (seconds).** Recompute every table and statistic in the report from `results/results.csv`:

```bash
python scripts/analyze.py --out /tmp/analysis   # compare with results/analysis/
```

**2. Re-evaluation (hours).** Re-run the whole evaluation on the 108 suites. For each suite this does compile, run the tests 3× to detect flaky tests, measure coverage, run the 18 seeded faults, run PIT, and detect smells:

```bash
python scripts/evaluate.py --out /tmp/results.csv              # all suites
python scripts/evaluate.py --only chatgpt --out /tmp/chatgpt.csv   # one configuration
python scripts/evaluate.py --validate --out /tmp/validation.csv    # reference suites only (quick check)
python scripts/blindspot.py run && python scripts/blindspot.py score   # blind-spot analysis
```

**3. Re-collection.** Ask the websites again with the same prompts and settings, then evaluate the new answers with the same pipeline. `scripts/collect.py` manages the chat order and puts each answer into `generated/`. The websites change their models without notice, so this gives a **new data point**, not the October 2026 answers.

### Scripts

| Script | Purpose |
|---|---|
| `evaluate.py` | The full evaluation pipeline. It writes `results.csv`. |
| `analyze.py` | Builds the summary tables, the statistical tests (Friedman, Wilcoxon signed-rank with Holm correction, Vargha–Delaney Â12), and the figures. |
| `smells.py` | Detects 11 test smells, using tsDetect's definitions; implemented with regular expressions. |
| `org_metrics.py` | Organization metrics: test methods, parameterized tests, LOC, assertions. |
| `blindspot.py` | Records the actual arguments each suite passes, and scores 86 input obligations in four groups: null, negative, zero/empty, and boundary. |
| `collect.py`, `make_prompts.py` | The collection tool and the prompt filler. |

## What cannot be replicated

- **The model behind each website.** ChatGPT, DeepSeek, and Meta AI show no model name, and any of the websites may change its model at any time.
- **Settings controlled by the vendors.** Hidden system prompts and sampling settings are not visible.
- **Automatic thinking.** Some websites decide for themselves whether to think. The log records whether each chat thought.
- **Account type.** ChatGPT was used with a free account; Claude and Gemini with paid accounts.

## Use of AI tools

Claude Code, an AI coding assistant, helped with several parts of this work:

- writing the evaluation scripts;
- drafting the six classes under test and the reference tests in `validation/`;
- classifying the failing tests;
- searching for and verifying the literature;
- drafting the report and the slides.

Claude models are also among the configurations under study. That is why the reference tests are used only to validate the classes and faults, and never as a baseline. All output was checked by the author.

## License and citation

Code (`scripts/`, `junit-eval/`, `validation/`) is released under the [MIT License](LICENSE). Data and documents are released under [CC BY 4.0](LICENSE-DATA.md).

If you use this package, please cite:

> Lei Luo. *Can We Trust AI-Written Unit Tests? A Comparative Study of LLM Chatbots Generating JUnit Tests across Vendors, Price Tiers, and Thinking Modes.* Master's project report, Northeastern University, 2026.
