package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

// Validation suite: checks the subject matches its Javadoc and that every seeded fault is detectable.
// Not an experimental baseline.
class ExpressionEvaluatorTest {

    private final ExpressionEvaluator eval = new ExpressionEvaluator(Map.of("x", 4L, "y_2", -3L));

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "1 + 2 * 3 | 7", "(1 + 2) * 3 | 9", "10 - 4 - 3 | 3", "2 ^ 3 ^ 2 | 512",
            "-2 ^ 2 | -4", "(-2) ^ 2 | 4", "-7 / 2 | -3", "-7 % 3 | -1", "7 % -3 | 1",
            "0 ^ 0 | 1", "2 * x + y_2 | 5", "\t 3+  4 | 7", "+5 | 5", "--5 | 5",
            "(-1) ^ 1000000000001 | -1", "2 ^ 62 | 4611686018427387904", "9223372036854775807 | 9223372036854775807"})
    void evaluates(String expression, long expected) {
        assertEquals(expected, eval.evaluate(expression));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1 / 0", "1 % 0", "2 ^ -1", "9223372036854775807 + 1", "2 ^ 63",
            "-9223372036854775807 - 2", "3037000500 * 3037000500"})
    void arithmeticErrors(String expression) {
        assertThrows(ArithmeticException.class, () -> eval.evaluate(expression));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "1 +", "(1 + 2", "1 + 2)", "1 2", "z", "X", "9223372036854775808", "1 # 2", "()"})
    void syntaxErrors(String expression) {
        assertThrows(IllegalArgumentException.class, () -> eval.evaluate(expression));
    }

    @Test
    void nullIsSyntaxError() {
        assertThrows(IllegalArgumentException.class, () -> eval.evaluate(null));
    }

    @Test
    void depthLimitIsInclusive() {
        String ok = "(".repeat(ExpressionEvaluator.MAX_DEPTH) + "1" + ")".repeat(ExpressionEvaluator.MAX_DEPTH);
        assertEquals(1, eval.evaluate(ok));
        String tooDeep = "(" + ok + ")";
        assertThrows(IllegalArgumentException.class, () -> eval.evaluate(tooDeep));
    }

    @Test
    void depthIsResetBetweenCallsAndSiblingsDoNotAccumulate() {
        String nested = "(".repeat(ExpressionEvaluator.MAX_DEPTH) + "1" + ")".repeat(ExpressionEvaluator.MAX_DEPTH);
        assertEquals(2, eval.evaluate(nested + " + " + nested));
        assertEquals(1, eval.evaluate(nested));
    }

    @Test
    void minValueDividedByMinusOneOverflows() {
        ExpressionEvaluator e = new ExpressionEvaluator(Map.of("m", Long.MIN_VALUE));
        assertThrows(ArithmeticException.class, () -> e.evaluate("m / -1"));
        assertEquals(0, e.evaluate("m % -1"));
    }

    @Test
    void nullMapEntriesRejected() {
        assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(null));
        java.util.HashMap<String, Long> m = new java.util.HashMap<>();
        m.put("a", null);
        assertThrows(NullPointerException.class, () -> new ExpressionEvaluator(m));
    }

    @Test
    void errorMessageHasPosition() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> eval.evaluate("1 + $"));
        assertTrue(ex.getMessage().contains("position 4"), ex.getMessage());
    }
}
