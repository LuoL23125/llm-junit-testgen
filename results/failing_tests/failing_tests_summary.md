# Failing-test root-cause coding（失败测试根因编码）

Source: `failing_tests_raw.csv` (142 rows). Coded file: `failing_tests_coded.csv` (same order, one row per failing test or parameterized case).
Each row was coded by opening the generated test method, the subject class + Javadoc in `junit-eval/src/main/java/edu/neu/testgen/`, and, where needed, the baseline section of `results/logs/<config>_<subject>_<run>.log`. The subject classes are correct by definition, so every failure is a mistake in the test.

Category definitions: `ARITH` = the expected value is miscalculated even though the rule was understood. `RULE` = a documented rule was misread. `PREC` = unary minus vs `^` precedence. `EXC` = the wrong exception is expected. `SETUP` = the test's own setup breaks a rule, so it fails before reaching the intended check. `BIGDEC` = scale/equals mistake. `OTHER` = none of these.

## (a) Category × config

| Category | chatgpt | gemini | llama | deepseek | claude-sonnet | claude-haiku | claude-opus | claude-opus-high | deepseek-think | Total |
|---|---|---|---|---|---|---|---|---|---|---|
| ARITH | 59 | 4 | 6 | 7 | 6 | 9 | 0 | 0 | 1 | 92 |
| RULE | 6 | 2 | 0 | 4 | 2 | 2 | 0 | 0 | 0 | 16 |
| PREC | 3 | 0 | 1 | 1 | 0 | 2 | 0 | 0 | 0 | 7 |
| EXC | 4 | 2 | 4 | 1 | 0 | 1 | 0 | 0 | 1 | 13 |
| SETUP | 2 | 5 | 4 | 0 | 0 | 1 | 0 | 0 | 0 | 12 |
| BIGDEC | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| OTHER | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 2 | 2 |
| **Total** | 74 | 13 | 15 | 13 | 8 | 15 | 0 | 0 | 4 | 142 |

Note: 41 of chatgpt's 74 rows (and 41 of its 59 ARITH rows) come from its two ShippingCostCalculator suites. In both suites the base cost was miscalculated and the error spread into almost every quote assertion. Without them, chatgpt has 33 failing rows.

## (b) Category × subject

| Category | BankAccount | ExpressionEvaluator | LruCache | ShippingCostCalculator | TextWrapper | TokenBucketRateLimiter | Total |
|---|---|---|---|---|---|---|---|
| ARITH | 3 | 11 | 2 | 45 | 29 | 2 | 92 |
| RULE | 1 | 0 | 4 | 0 | 8 | 3 | 16 |
| PREC | 0 | 7 | 0 | 0 | 0 | 0 | 7 |
| EXC | 3 | 9 | 0 | 0 | 1 | 0 | 13 |
| SETUP | 3 | 8 | 0 | 0 | 0 | 1 | 12 |
| BIGDEC | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| OTHER | 0 | 0 | 0 | 2 | 0 | 0 | 2 |
| **Total** | 10 | 35 | 6 | 47 | 38 | 6 | 142 |

Observations（观察）:
- **No BIGDEC failures.** Every Shipping failure compares values with the correct scale, and the numbers really differ.
- The 29 TextWrapper ARITH rows are almost all **character-count / line-fit miscounts**. A typical case: `"a b c d"` is exactly 7 characters, but the test assumes it does not fit in width 7. These are counting slips, not rule misreads.
- The 8 TextWrapper RULE rows are almost all the **"same paragraph"** rule: the test treats a line before `\n` as a non-last line and pads it. This happened in deepseek run2 (3), gemini (2), chatgpt and claude-haiku.
- In ExpressionEvaluator, 8 SETUP + 1 EXC rows share one root cause: **`Long.MIN_VALUE` cannot be written as a literal**. `-9223372036854775808` is unary minus applied to an out-of-range literal, so it throws IllegalArgumentException first. The 6 EXC rows that expect overflow from `(-2)^63` or `0 - MAX - 1` are the mirror-image boundary mistake: the result is exactly `Long.MIN_VALUE`, so nothing overflows.

## (c) Documented

| documented | count |
|---|---|
| yes | 132 |
| partly | 8 |
| no | 2 |

- `partly`: 6 EXC rows (the overflow rule is documented, but knowing that the result is exactly `Long.MIN_VALUE` needs Java long-range knowledge), plus 2 TokenBucket rows. In those two, the spec states the reference-time / leftover-time semantics only through an example and the clock-backwards sentence.
- `no`: the 2 OTHER rows (a JUnit `@CsvSource` whitespace-trimming pitfall, unrelated to the subject spec).

## (d) Representative examples

| # | Category | config / subject / run | test | expected vs actual | Explanation |
|---|---|---|---|---|---|
| 1 | ARITH | chatgpt / ShippingCostCalculator / run1 | `domesticStandardShippingWithoutPromo` | 6.25 vs 6.45 | 1 kg DOMESTIC = (5.00 + 1.20) × 1.04 = 6.45. The test's figures imply 6.25 before the fuel surcharge, and that wrong base value propagates to 20 assertions in the suite. |
| 2 | ARITH | deepseek / TextWrapper / run1 | `justifyEvenlyDivisibleSpaces` | `a  b  c` vs `a b c d` | The padding math in the comment is right, but `"a b c d"` (7 chars) fits in width 7, so it is the single unpadded last line. |
| 3 | RULE | gemini / TextWrapper / run1 | `justifyEvenDistribution` | `[a  b  c, d]` vs `[a b c, d]` | For input `"a b c\nd"`, `d` is a separate paragraph, so `a b c` is the last line of its paragraph and is not padded. |
| 4 | RULE | claude-haiku / LruCache / run2 | `statsAccumulateAcrossResize` | hits 1 vs 2 | `resize(1)` on a cache holding one entry evicts nothing, so the next `get` is a hit. |
| 5 | RULE | deepseek / TokenBucketRateLimiter / run2 | `subtractsElapsedTimeFromMultiplePeriods` | 250 vs 50 | `nanosUntilAvailable` refills lazily first (+4 tokens), so only 1 period minus 50 ns remains. |
| 6 | PREC | llama / ExpressionEvaluator / run1 | `powerExponentZero` | 1 vs -1 | `-5 ^ 0` = -(5^0) = -1. The test's own comment notices this, but the wrong assertion stays. |
| 7 | EXC | deepseek / BankAccount / run1 | `constructorRejectsNullId` | NPE vs IAE | The Javadoc says a null or blank id throws IllegalArgumentException. |
| 8 | EXC | gemini / ExpressionEvaluator / run2 | `testPowerOverflow` | ArithmeticException vs none | `(-2) ^ 63` = `Long.MIN_VALUE`, which is representable, so there is no overflow. |
| 9 | SETUP | gemini / ExpressionEvaluator / run2 | `testMultiplicationOverflow` | ArithmeticException vs IAE | `Long.MIN_VALUE + " * 2"` builds the literal 9223372036854775808, which is too large. Parsing fails before the multiplication. |
| 10 | SETUP | claude-haiku / BankAccount / run2 | `incomingTransfersDoNotCountTowardReceiverDailyLimit` | — vs IllegalStateException | The setup transfers 100000 from the sender, which already exceeds the sender's 50000 daily limit. |
| 11 | OTHER | deepseek-think / ShippingCostCalculator / run1 | `unknownOrWrongCasePromo[3]`, `[4]` | IAE vs none | `@CsvSource` trims unquoted whitespace, so `"SHIP10 "` and `" FLAT3"` arrive as valid codes. |

## (e) Rows not classified with full confidence

Each row has one primary category. The rows below have plausible alternatives; all are flagged in the `notes` column of the CSV (row numbers are 0-based data-row indices in input order).

| Row | config / subject / run / test | Assigned | Alternative | Why uncertain |
|---|---|---|---|---|
| 14 | chatgpt / LruCache / run2 / `manyOperationsMaintainValidOrderAndSize` | ARITH | RULE | Multi-step trace error. The expected `[2,5,6]` cannot be tied to one specific misread rule. |
| 58 | chatgpt / TextWrapper / run1 / `justifyDoesNotPadLastLineOfParagraph` | ARITH | RULE | Leaves the non-last line `one two` unpadded. No comment shows whether this is a count slip or an ignored padding rule. The same model got this case right in run2. |
| 64, 68, 69 | chatgpt / TextWrapper / run1 & run2 (long-word tests) | ARITH | RULE / OTHER | Expected pieces are 4 characters while the width is 5 or 6, and short words are split too. The expected output is internally inconsistent and does not follow any single rule. |
| 73 | chatgpt / TokenBucketRateLimiter / run2 / `nanosUntilAvailableAfterClockMovesBackwardsUsesNonNegativeElapsedTime` | SETUP | RULE | The test intends a backwards clock but moves it forward (0 → 50), then ignores the 50 ns already elapsed. |
| 91 | claude-sonnet / LruCache / run1 / `putAfterShrinkUsesNewCapacity` | RULE | ARITH | The test expects 3 evictions, but its own `keysInOrder` assertion `[c, d]` matches 2. The run2 counterpart (row 92) consistently expects 3, which suggests a systematic misbelief. |
| 80, 82 | claude-haiku / TextWrapper / run1 | ARITH | RULE | The comment says the line is padded, but the expected string is unpadded. Coded as a slip, based on the comment. |
| 1 | chatgpt / BankAccount / run2 / `withdrawalCanUseEntireDailyLimitAcrossMultipleOperations` | RULE | ARITH | The test asserts the amount withdrawn instead of the remaining limit. This could be a misread of `remainingDailyLimitCents` or a slip. |
| 6, 7, 10, 11, 114, 120 | chatgpt, gemini / ExpressionEvaluator (`(-2)^63`, `0-MAX-1`) | EXC | ARITH | The wrong exception expectation comes from an off-by-one judgement about the long boundary. |

Data-quality note: in 15 raw rows (75–77, 109, 112–124) the input CSV has the Surefire message merged into the `test` column, and `line` / `message` are empty. These fields were copied to the coded CSV unchanged. The method name and parameter index were read from that merged text. Row 4's case index `[25]` comes from the Maven log.
