# Input blind-spot analysis (2026-11-23)

Method after BlindSpotEval (Shi et al., 2026, arXiv:2610.32548): `python scripts/blindspot.py run` instruments a copy of the six classes (one `Probe.log` call per public method with arguments; behavior unchanged) and runs each generated suite once; `python scripts/blindspot.py score` checks 86 Javadoc-derived obligations (16 null, 16 negative, 25 zero/empty, 29 boundary).

- `args/` — distinct argument tuples per suite (104 compiled suites; the 4 non-compiling suites have no data)
- `obligations_detail.csv` — every suite × obligation (met 0/1)
- `obligations_per_suite.csv` — per-suite totals by category

Headline (runs 1–2): null 100%, negative 97%, zero/empty 98%, boundary 89%, all 95%; 60/104 suites met every obligation. Least met: withdrawal of daily limit + 1 (7/16), truncation string maxLength + 1 (8/17), resize to size − 1 (9/18). Spearman with seeded-fault detection ρ = 0.11 (p = 0.29), with mutation score ρ = −0.04 (p = 0.71). Report §6.10.3.

Spot check: for `withdraw-daily-plus-1`, 15 of 16 suites agreed with a source-code search; the one disagreement (llama run2) uses `DAILY_WITHDRAWAL_LIMIT_CENTS + 1` only inside an assertion, not as an argument, so the dynamic result is correct.
