# Statistics

Friedman blocks = subjects (runs averaged). Pairwise: Wilcoxon signed-rank on subject means, Holm-adjusted. Effect size: Vargha-Delaney Â12 on all observations (>0.5 = first config better on a higher-is-better metric).

## View: as-is

### EQ1 · Pass rate on correct code
Friedman χ² = 9.08, p = 0.0592 (k = 5, blocks = 6)

| Pair | Â12 | magnitude | p (Holm) |
|---|---|---|---|
| chatgpt vs gemini | 0.19 | large | 0.562 |
| chatgpt vs llama | 0.28 | large | 1.000 |
| chatgpt vs deepseek | 0.25 | large | 1.000 |
| chatgpt vs claude-sonnet | 0.09 | large | 0.312 |
| gemini vs llama | 0.59 | small | 0.562 |
| gemini vs deepseek | 0.58 | small | 0.875 |
| gemini vs claude-sonnet | 0.51 | negligible | 1.000 |
| llama vs deepseek | 0.48 | negligible | 1.000 |
| llama vs claude-sonnet | 0.37 | small | 1.000 |
| deepseek vs claude-sonnet | 0.42 | small | 1.000 |

### EQ1 · Branch coverage
Friedman χ² = 6.26, p = 0.1805 (k = 5, blocks = 6)

| Pair | Â12 | magnitude | p (Holm) |
|---|---|---|---|
| chatgpt vs gemini | 0.56 | small | 1.000 |
| chatgpt vs llama | 0.47 | negligible | 1.000 |
| chatgpt vs deepseek | 0.54 | negligible | 1.000 |
| chatgpt vs claude-sonnet | 0.40 | small | 1.000 |
| gemini vs llama | 0.42 | small | 1.000 |
| gemini vs deepseek | 0.50 | negligible | 1.000 |
| gemini vs claude-sonnet | 0.35 | medium | 1.000 |
| llama vs deepseek | 0.56 | negligible | 1.000 |
| llama vs claude-sonnet | 0.44 | negligible | 1.000 |
| deepseek vs claude-sonnet | 0.39 | small | 1.000 |

### EQ1 · Mutation score
Friedman χ² = 10.35, p = 0.0349 (k = 5, blocks = 6)

| Pair | Â12 | magnitude | p (Holm) |
|---|---|---|---|
| chatgpt vs gemini | 0.48 | negligible | 1.000 |
| chatgpt vs llama | 0.33 | medium | 1.000 |
| chatgpt vs deepseek | 0.45 | negligible | 1.000 |
| chatgpt vs claude-sonnet | 0.24 | large | 0.312 |
| gemini vs llama | 0.40 | small | 1.000 |
| gemini vs deepseek | 0.48 | negligible | 1.000 |
| gemini vs claude-sonnet | 0.31 | medium | 0.562 |
| llama vs deepseek | 0.63 | small | 1.000 |
| llama vs claude-sonnet | 0.41 | small | 0.875 |
| deepseek vs claude-sonnet | 0.30 | medium | 0.562 |

### EQ1 · Seeded-fault detection
Friedman χ² = 10.07, p = 0.0393 (k = 5, blocks = 6)

| Pair | Â12 | magnitude | p (Holm) |
|---|---|---|---|
| chatgpt vs gemini | 0.36 | small | 1.000 |
| chatgpt vs llama | 0.34 | medium | 1.000 |
| chatgpt vs deepseek | 0.49 | negligible | 1.000 |
| chatgpt vs claude-sonnet | 0.36 | small | 1.000 |
| gemini vs llama | 0.43 | small | 1.000 |
| gemini vs deepseek | 0.62 | small | 1.000 |
| gemini vs claude-sonnet | 0.50 | negligible | 1.000 |
| llama vs deepseek | 0.66 | medium | 1.000 |
| llama vs claude-sonnet | 0.57 | small | 1.000 |
| deepseek vs claude-sonnet | 0.38 | small | 1.000 |

### EQ1 · Share of tests with smells
Friedman χ² = 11.07, p = 0.0258 (k = 5, blocks = 6)

| Pair | Â12 | magnitude | p (Holm) |
|---|---|---|---|
| chatgpt vs gemini | 0.66 | medium | 0.312 |
| chatgpt vs llama | 0.60 | small | 1.000 |
| chatgpt vs deepseek | 0.74 | large | 0.312 |
| chatgpt vs claude-sonnet | 0.62 | small | 0.938 |
| gemini vs llama | 0.42 | small | 1.000 |
| gemini vs deepseek | 0.60 | small | 1.000 |
| gemini vs claude-sonnet | 0.42 | small | 1.000 |
| llama vs deepseek | 0.73 | large | 0.312 |
| llama vs claude-sonnet | 0.49 | negligible | 1.000 |
| deepseek vs claude-sonnet | 0.31 | medium | 0.438 |

### EQ2 · Claude tier ladder (adjacent Â12)

| Metric | Haiku→Sonnet Â12 | Sonnet→Opus Â12 | Haiku→Opus Â12 |
|---|---|---|---|
| Pass rate on correct code | 0.53 | 0.69 | 0.69 |
| Branch coverage | 0.55 | 0.49 | 0.53 |
| Mutation score | 0.57 | 0.46 | 0.52 |
| Seeded-fault detection | 0.50 | 0.61 | 0.61 |
| Share of tests with smells | 0.72 | 0.48 | 0.69 |

### EQ3 · Thinking on vs off (Â12 = P(thinking beats no thinking))

| Pair | Metric | Â12 | magnitude | Wilcoxon p (subject means) |
|---|---|---|---|---|
| claude-opus-high vs claude-opus | Pass rate on correct code | 0.54 | negligible | 1.000 |
| claude-opus-high vs claude-opus | Branch coverage | 0.51 | negligible | 1.000 |
| claude-opus-high vs claude-opus | Mutation score | 0.58 | small | 0.250 |
| claude-opus-high vs claude-opus | Seeded-fault detection | 0.54 | negligible | 1.000 |
| claude-opus-high vs claude-opus | Share of tests with smells | 0.61 | small | 0.094 |
| deepseek-think vs deepseek | Pass rate on correct code | 0.60 | small | 0.812 |
| deepseek-think vs deepseek | Branch coverage | 0.56 | negligible | 0.750 |
| deepseek-think vs deepseek | Mutation score | 0.58 | small | 0.625 |
| deepseek-think vs deepseek | Seeded-fault detection | 0.53 | negligible | 0.625 |
| deepseek-think vs deepseek | Share of tests with smells | 0.60 | small | 0.219 |

## View: repaired

### EQ1 · Pass rate on correct code
Friedman χ² = 9.08, p = 0.0592 (k = 5, blocks = 6)

| Pair | Â12 | magnitude | p (Holm) |
|---|---|---|---|
| chatgpt vs gemini | 0.19 | large | 0.500 |
| chatgpt vs llama | 0.21 | large | 1.000 |
| chatgpt vs deepseek | 0.19 | large | 0.312 |
| chatgpt vs claude-sonnet | 0.09 | large | 0.312 |
| gemini vs llama | 0.55 | negligible | 1.000 |
| gemini vs deepseek | 0.54 | negligible | 1.000 |
| gemini vs claude-sonnet | 0.51 | negligible | 1.000 |
| llama vs deepseek | 0.47 | negligible | 1.000 |
| llama vs claude-sonnet | 0.40 | small | 1.000 |
| deepseek vs claude-sonnet | 0.45 | negligible | 1.000 |

### EQ1 · Branch coverage
Friedman χ² = 7.56, p = 0.1093 (k = 5, blocks = 6)

| Pair | Â12 | magnitude | p (Holm) |
|---|---|---|---|
| chatgpt vs gemini | 0.56 | small | 1.000 |
| chatgpt vs llama | 0.42 | small | 1.000 |
| chatgpt vs deepseek | 0.50 | negligible | 1.000 |
| chatgpt vs claude-sonnet | 0.40 | small | 1.000 |
| gemini vs llama | 0.37 | small | 1.000 |
| gemini vs deepseek | 0.45 | negligible | 1.000 |
| gemini vs claude-sonnet | 0.35 | medium | 1.000 |
| llama vs deepseek | 0.57 | small | 1.000 |
| llama vs claude-sonnet | 0.48 | negligible | 1.000 |
| deepseek vs claude-sonnet | 0.42 | small | 1.000 |

### EQ1 · Mutation score
Friedman χ² = 13.20, p = 0.0103 (k = 5, blocks = 6)

| Pair | Â12 | magnitude | p (Holm) |
|---|---|---|---|
| chatgpt vs gemini | 0.48 | negligible | 1.000 |
| chatgpt vs llama | 0.27 | large | 0.781 |
| chatgpt vs deepseek | 0.40 | small | 1.000 |
| chatgpt vs claude-sonnet | 0.24 | large | 0.312 |
| gemini vs llama | 0.34 | medium | 0.562 |
| gemini vs deepseek | 0.43 | small | 1.000 |
| gemini vs claude-sonnet | 0.31 | medium | 0.562 |
| llama vs deepseek | 0.66 | medium | 0.562 |
| llama vs claude-sonnet | 0.45 | negligible | 1.000 |
| deepseek vs claude-sonnet | 0.33 | medium | 0.562 |

### EQ1 · Seeded-fault detection
Friedman χ² = 10.56, p = 0.0320 (k = 5, blocks = 6)

| Pair | Â12 | magnitude | p (Holm) |
|---|---|---|---|
| chatgpt vs gemini | 0.36 | small | 1.000 |
| chatgpt vs llama | 0.28 | large | 1.000 |
| chatgpt vs deepseek | 0.45 | negligible | 1.000 |
| chatgpt vs claude-sonnet | 0.36 | small | 1.000 |
| gemini vs llama | 0.38 | small | 1.000 |
| gemini vs deepseek | 0.59 | small | 1.000 |
| gemini vs claude-sonnet | 0.50 | negligible | 1.000 |
| llama vs deepseek | 0.69 | medium | 1.000 |
| llama vs claude-sonnet | 0.62 | small | 1.000 |
| deepseek vs claude-sonnet | 0.41 | small | 1.000 |

### EQ1 · Share of tests with smells
Friedman χ² = 11.07, p = 0.0258 (k = 5, blocks = 6)

| Pair | Â12 | magnitude | p (Holm) |
|---|---|---|---|
| chatgpt vs gemini | 0.66 | medium | 0.312 |
| chatgpt vs llama | 0.60 | small | 1.000 |
| chatgpt vs deepseek | 0.74 | large | 0.312 |
| chatgpt vs claude-sonnet | 0.62 | small | 0.938 |
| gemini vs llama | 0.42 | small | 1.000 |
| gemini vs deepseek | 0.60 | small | 1.000 |
| gemini vs claude-sonnet | 0.42 | small | 1.000 |
| llama vs deepseek | 0.73 | large | 0.312 |
| llama vs claude-sonnet | 0.49 | negligible | 1.000 |
| deepseek vs claude-sonnet | 0.31 | medium | 0.438 |

### EQ2 · Claude tier ladder (adjacent Â12)

| Metric | Haiku→Sonnet Â12 | Sonnet→Opus Â12 | Haiku→Opus Â12 |
|---|---|---|---|
| Pass rate on correct code | 0.53 | 0.75 | 0.75 |
| Branch coverage | 0.55 | 0.54 | 0.58 |
| Mutation score | 0.57 | 0.50 | 0.57 |
| Seeded-fault detection | 0.50 | 0.67 | 0.67 |
| Share of tests with smells | 0.72 | 0.48 | 0.69 |

### EQ3 · Thinking on vs off (Â12 = P(thinking beats no thinking))

| Pair | Metric | Â12 | magnitude | Wilcoxon p (subject means) |
|---|---|---|---|---|
| claude-opus-high vs claude-opus | Pass rate on correct code | 0.50 | negligible | 1.000 |
| claude-opus-high vs claude-opus | Branch coverage | 0.47 | negligible | 1.000 |
| claude-opus-high vs claude-opus | Mutation score | 0.55 | negligible | 0.500 |
| claude-opus-high vs claude-opus | Seeded-fault detection | 0.50 | negligible | 1.000 |
| claude-opus-high vs claude-opus | Share of tests with smells | 0.61 | small | 0.094 |
| deepseek-think vs deepseek | Pass rate on correct code | 0.62 | small | 0.625 |
| deepseek-think vs deepseek | Branch coverage | 0.57 | small | 0.500 |
| deepseek-think vs deepseek | Mutation score | 0.60 | small | 0.062 |
| deepseek-think vs deepseek | Seeded-fault detection | 0.54 | negligible | 0.750 |
| deepseek-think vs deepseek | Share of tests with smells | 0.60 | small | 0.219 |

